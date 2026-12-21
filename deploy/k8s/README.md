# d:\myproject\agentos-platform\deploy\k8s\README.md
# Kubernetes 部署

## 目录

```
deploy/k8s/
├── base/                    生产基线（多副本、OIDC、网络策略）
│   ├── kustomization.yaml
│   ├── namespace.yaml
│   ├── configmap.yaml       非敏感配置
│   ├── secret.example.yaml 模板，不要 apply
│   ├── postgres.yaml        StatefulSet + 持久卷
│   ├── agentos-app.yaml     后端 Deployment / Service / PDB
│   ├── agentos-web.yaml    控制台 Deployment / Service
│   ├── migrate-job.yaml    数据库迁移 Job（单独 apply）
│   ├── ingress.yaml
│   ├── networkpolicy.yaml  默认拒绝 + 逐条放行
│   └── migrations/         迁移 SQL 副本（与源码逐字节一致，由测试守护）
└── overlays/
    └── dev/                试点环境：单副本、演示认证
```

## 部署顺序（顺序本身就是要求）

```powershell
# 0. 校验清单（无集群也可执行）
.\scripts\validate-k8s.ps1

# 1. 命名空间与配置（含 agentos-migrations ConfigMap）
kubectl apply -k deploy/k8s/base

# 2. 密钥（不要 apply secret.example.yaml）
kubectl -n agentos create secret generic agentos-secrets `
  --from-literal=AGENTOS_DB_PASSWORD='<来自密钥管理>'

# 3. 等数据库就绪
kubectl -n agentos rollout status statefulset/agentos-postgres

# 4. 迁移必须在应用之前完成并成功
kubectl -n agentos delete job agentos-migrate --ignore-not-found
kubectl -n agentos apply -f deploy/k8s/base/migrate-job.yaml
kubectl -n agentos wait --for=condition=complete job/agentos-migrate --timeout=300s

# 5. 滚动应用
kubectl -n agentos rollout status deployment/agentos-app
kubectl -n agentos rollout status deployment/agentos-web
```

> 为什么迁移独立成 Job：迁移失败时必须停在应用之前。
> 若由应用启动时顺手建表，一个失败的迁移会表现为「应用起来了但一半接口 500」。

## 必改的值

| 位置 | 值 | 说明 |
|---|---|---|
| `configmap.yaml` | `AGENTOS_IDP_ISSUER` / `CLIENT_ID` / `JWKS_URI` | 你的 IdP |
| `configmap.yaml` | `AGENTOS_CORS_ALLOWEDORIGINS` | 实际前端来源（注意 Spring 宽松绑定会去掉连字符） |
| `ingress.yaml` | `host`、`tls.secretName` | 你的域名与证书 |
| `kustomization` / `images` | 镜像仓库地址与标签 | 不得使用 `latest` |
| `agentos-app.yaml` | `replicas`、资源请求与上限 | 按实际负载 |

## 为什么生产必须是 OIDC

`AGENTOS_IDP_MODE=demo` 时后端**不校验 IdP 令牌**，任何已登记账号都能登录。
`base` 固定为 `oidc`，且 `oidc` 模式下缺少 `issuer`/`client-id` 会让应用**启动失败**，
而不是静默回退。`overlays/dev` 才显式改回 `demo`。

部署后确认：

```powershell
curl https://<host>/api/agentos/health
# 期望 idpMode 为 "OIDC"；若为 DEMO 说明认证没有真正接入
```

## 前置条件

- 集群已安装 ingress-nginx（`ingressClassName: nginx`）。
- 集群已安装 cert-manager（或替换 TLS 注解）。
- CNI 支持 NetworkPolicy。**不支持时这些策略会被静默忽略**，
  请用 `kubectl -n agentos get networkpolicy` 与应用侧连通性测试确认。
  已在 Docker Desktop 集群实测：带 `app=agentos-migrate` 标签的 Pod 可 `pg_isready` 连库，
  不带放行标签的 Pod 返回 `no response`。
- Ingress 路由与 TLS 签发尚未全部验证：曾用 ingress-nginx v1.12.1 在 Docker Desktop
  集群完成 HTTP 路由烟测（正确 Host 返回 308 重定向，说明规则命中），但 TLS 签发需要
  cert-manager 与真实域名；HTTPS 路径涉及修改 Ingress/创建 Secret，需另行授权或在目标集群验证。
- 存在默认 StorageClass，或为 `volumeClaimTemplates` 指定 `storageClassName`。

## 已知边界

- PostgreSQL 为单副本 StatefulSet，没有备份 Job；生产应使用托管数据库或补齐备份。
- 控制台镜像需要联网执行 `npm ci`；离线环境需先构建并推送镜像。
- 没有配置 HPA：副本数按容量评估手工调整。

## 在 Docker Desktop 的 Kubernetes 上验证（最小安装）

本地单节点集群足以验证清单的真实行为（探针、网络策略、迁移顺序、卷挂载）。
本节记录的是**实际跑通过**的步骤，以及只有真集群才会暴露的问题。

### 启用

Docker Desktop → Settings → Kubernetes → 勾选 **Enable Kubernetes** → Apply & Restart。
不需要 Dashboard 等附加组件。若启用后 `docker desktop kubernetes status` 一直停在
`stopped`，先 `docker desktop restart`，仍不行再 `docker desktop kubernetes reset-cluster`。

> 镜像拉取失败时（常见于镜像加速器不可用），可用
> `docker pull docker.io/kindest/node:<版本>` 显式走官方源，再重启 Docker Desktop。

### 把本地镜像送进集群

kind 模式下节点有自己的 containerd，**宿主机 `docker build` 出的镜像不会自动可见**，
`imagePullPolicy: IfNotPresent` 会退化成去 registry 拉取而失败。必须显式导入：

```powershell
docker save -o agentos-images.tar agentos-app:dev agentos-web:dev
docker cp agentos-images.tar desktop-control-plane:/agentos-images.tar
docker exec desktop-control-plane ctr -n k8s.io images import /agentos-images.tar
```

导入后把工作负载的 `imagePullPolicy` 设为 `Never`（或改用 `kind load docker-image`）。

### 部署与验证

```powershell
kubectl apply -k deploy/k8s/overlays/dev
kubectl -n agentos create secret generic agentos-secrets `
  --from-literal=AGENTOS_DB_PASSWORD=agentos `
  --from-literal=AGENTOS_SESSION_SECRET=dev-session-secret
kubectl -n agentos wait --for=condition=ready pod/agentos-postgres-0 --timeout=180s
kubectl -n agentos apply -f deploy/k8s/base/migrate-job.yaml
kubectl -n agentos wait --for=condition=complete job/agentos-migrate --timeout=180s
kubectl -n agentos rollout status deploy/agentos-app deploy/agentos-web

# 端到端（演示模式下账号固定为 demo-user）
kubectl -n agentos port-forward svc/agentos-web 18080:80
```

### 只有真集群才会暴露的问题（已修复并被校验脚本覆盖）

| 现象 | 根因 | 修复 |
|---|---|---|
| 迁移 Job 连库超时（不是报错） | 默认拒绝入站，数据库只放行 `agentos-app` | 给迁移 Pod 打 `app: agentos-migrate` 标签并在策略中放行 |
| 应用能连库但全部接口失败 | PostgreSQL 初始化用户是 `postgres`，应用配置是 `agentos_app` | 统一 `POSTGRES_USER` 与 `AGENTOS_DB_USER` |
| 控制台 CrashLoopBackOff | 非 root + 只读根文件系统下 `/var/cache/nginx`、`/etc/nginx/conf.d` 不可写 | 挂载 emptyDir 并设置 `fsGroup` |
| 控制台探针一直失败 | nginx 监听 80，探针与 Service 指向 8080 | 由挂载可写的 `conf.d` 让模板渲染出 8080 配置 |

这些检查已加入 `scripts/validate-k8s.ps1`，静态阶段即可发现。
