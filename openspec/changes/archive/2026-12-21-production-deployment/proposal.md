# Proposal · 生产部署产物（Kubernetes）

## What & Why

当前仓库只有一份开发用 `docker-compose.dev.yml`：一个 PostgreSQL 容器。
没有任何镜像定义、Kubernetes 清单或迁移编排，因此「生产部署」这件事目前
只存在于文档描述里。

后果是可判定的：无法回答「应用怎么打包、几个副本、数据库迁移何时执行、
密钥从哪里来、故障实例会不会继续接流量」。这些问题的答案不能靠口头约定。

本次产出可执行、可校验的部署产物：后端与控制台镜像、Kubernetes 基线清单与
试点 overlay、迁移 Job，以及一个能在**没有集群**时也运行的清单校验脚本。

## Non-goals

- 不搭建真实集群（本机没有可用集群；清单通过渲染与约束校验验证）。
- 不做 HPA / 自动扩缩容（副本数按容量评估手工设置）。
- 不做数据库备份 Job（生产应使用托管数据库，已在 README 的已知边界中声明）。
- 不改动应用业务逻辑。

## What changes

| 位置 | 变化 |
|---|---|
| `deploy/docker/` | 后端与控制台镜像定义、nginx 同源代理模板 |
| `.dockerignore` | 排除测试产物，只放行已验证的可执行 jar |
| `deploy/k8s/base/` | 命名空间、配置、PostgreSQL、后端、控制台、Ingress、网络策略、迁移 Job |
| `deploy/k8s/overlays/dev/` | 试点环境：单副本、演示认证 |
| `scripts/validate-k8s.ps1` | 无集群也可执行的清单约束校验 |
| `agentos-app/.../MigrationsInSyncTest.java` | 守护迁移 SQL 副本不漂移 |
| `WebCorsConfiguration` | 补上 `PUT`/`DELETE`（回查规则端点需要） |
| `docs/DEPLOYMENT.md`、`deploy/k8s/README.md` | 部署说明 |

## 影响

- 向后兼容：只新增部署产物与一个 CORS 方法列表修正。
- 修正的缺陷：回查规则端点使用 `PUT`/`DELETE`，但 CORS 只允许 `GET`/`POST`/`OPTIONS`，
  浏览器跨源调用会在预检阶段被拦截，且后端没有任何日志。
- 真实约束：镜像内不能编译（上游构件不在构建上下文中），已在文档中说明原因与分工。
