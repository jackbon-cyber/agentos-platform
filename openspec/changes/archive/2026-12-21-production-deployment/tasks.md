# Tasks · 生产部署产物（Kubernetes）

## 依赖关系

```
T1 ─► T2 ─► T3 ─► T4
      └─► T5
T3 ─► T6
```

## 1. 镜像

- [x] 1.1 `Dockerfile.backend`：运行镜像只打包已验证 jar，非 root，堆上限由容器内存推导
- [x] 1.2 `Dockerfile.web`：构建静态资源 + nginx，上游地址由环境变量注入
- [x] 1.3 `nginx.conf.template`：同源代理 `/api`、SPA 回退、透传会话头
- [x] 1.4 `.dockerignore`：排除测试产物，只放行可执行 jar
- [x] 1.5 真实 `docker build` 通过，并以 `docker run` 连真实数据库验证健康响应

## 2. 配置

- [x] 2.1 `configmap.yaml`：非敏感配置，生产固定 `oidc`
- [x] 2.2 `secret.example.yaml`：仅占位，注释说明注入方式
- [x] 2.3 修正 `WebCorsConfiguration` 缺少 `PUT`/`DELETE`（回查规则端点需要）

## 3. 工作负载

- [x] 3.1 PostgreSQL StatefulSet + 持久卷 + 探针
- [x] 3.2 后端 Deployment：2 副本、三种探针、`maxUnavailable: 0`、优雅停机、只读根文件系统
- [x] 3.3 控制台 Deployment + Service
- [x] 3.4 PodDisruptionBudget
- [x] 3.5 Ingress（`/api` 直连后端，其余到控制台）

## 4. 迁移

- [x] 4.1 `migrate-job.yaml`：按顺序执行 V1–V6
- [x] 4.2 迁移 SQL 副本放入 `deploy/k8s/base/migrations/`
- [x] 4.3 `MigrationsInSyncTest`：逐字节比对，且文件集合不多不少

## 5. 安全

- [x] 5.1 默认拒绝入站 + 逐条放行（后端、数据库、控制台）
- [x] 5.2 文档声明「CNI 不支持时策略被静默忽略」这一前提

## 6. 校验与文档

- [x] 6.1 `scripts/validate-k8s.ps1`：15 项约束
- [x] 6.2 用故意残缺的清单证明校验会失败（13 项未通过）
- [x] 6.3 `kubectl kustomize` 渲染 base 与 dev overlay 均通过
- [x] 6.4 `deploy/k8s/README.md`：部署顺序、必改值、已知边界
- [x] 6.5 同步 `docs/DEPLOYMENT.md`
- [x] 6.6 后端 `mvn verify` 136 项通过

## 7. 遗留（需要真实集群）

- [ ] 7.1 在真实集群上验证 TLS 签发（当前无 cert-manager/真实域名；HTTP 路由已烟测通过：
      ingress-nginx v1.12.1 已安装，Ingress 分配到地址，带 `Host: agentos.example.com`
      的 HTTP 请求返回 nginx 的 308 永久重定向，证明规则命中。HTTPS 路径未做，因为
      修改 Ingress/创建 TLS Secret 需要额外授权。）
- [x] 7.2 确认集群 CNI 实际执行 NetworkPolicy（2026-12-21：在 Docker Desktop 集群用 `pg_isready` 探针验证；带 `app=agentos-migrate` 标签可连库，不带放行标签 `no response`）
- [x] 7.3 数据库备份与恢复演练（2026-12-22：`pg_dump -Fc -n agentos` 备份 32,907 字节；
      恢复到 `agentos_restore_test` 后 10 张表齐全，artifact_version=2、release_record=3、
      business_state=0、audit_event=3 与原库完全一致；临时库已清理。）
- [ ] 7.4 HPA 与容量压测
- [ ] 7.5 控制台镜像的离线构建（无网络时 `npm ci` 依赖预置缓存）
