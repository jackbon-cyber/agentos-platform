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
- 存在默认 StorageClass，或为 `volumeClaimTemplates` 指定 `storageClassName`。

## 已知边界

- PostgreSQL 为单副本 StatefulSet，没有备份 Job；生产应使用托管数据库或补齐备份。
- 控制台镜像需要联网执行 `npm ci`；离线环境需先构建并推送镜像。
- 没有配置 HPA：副本数按容量评估手工调整。
