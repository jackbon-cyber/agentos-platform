# Proposal · 制品发布中心（Release Center）

## What & Why

AgentOS 的制品（本体模型、Agent 配置、Action 定义、Policy）目前只能直接改配置或重启，没有任何版本、发布、灰度或回滚机制。评估报告（`docs/FDE_LANDING_ASSESSMENT.md`）确认三个仓库都不存在发布管理实现，唯一的 `Rollback` 是 `agent-platform` 测试中的装配失败回滚。

后果是可判定的：一次错误的本体或 Action 变更无法灰度发现，也无法快速恢复到上一版本，生产事故只能人工处置。企业交付的八个工作区里，Release Center 是唯一完全缺失的一个。

本项目要提供的是：制品版本登记、按环境发布、灰度比例、回滚，以及可审计的发布记录。

## Non-goals

- 不做跨集群或跨云的部署编排（K8s 清单只提供标准形态，见 `docs/adr/0006`）。
- 不重写上游 `ArtifactRepository`，只复用它存取制品内容。
- 不做完整的 UI 设计器，只做可操作的工作台页面。
- 不做制品内容的 diff 与合并。
- 不替代 CI，不触发构建。

## What changes

| 位置 | 变化 |
|---|---|
| `agentos-release-center`（新模块） | 领域模型与发布服务：版本登记、发布、灰度、回滚 |
| `agentos-spi` | 新增 `ArtifactVersion`、`ReleaseRecord`、`ReleaseRequest`、`ReleaseEnvironment` 等 DTO |
| `agentos-app` 迁移 | `V5__release.sql`：`agentos.artifact_version`、`agentos.release_record`（含 `tenant_id` 与 RLS） |
| `agentos-app` | `ReleaseController`：制品、版本、发布、回滚、查询端点 |
| `agentos-studio-web` | 工作台外壳与 Release Center 页面 |
| 测试 | 模块单测、存储集成测试（含跨租户）、REST 测试、Playwright 端到端 |

## 影响

- 向后兼容：全部为新增，不改动既有端点与表。
- 安全影响：发布与回滚是高风险操作，必须认证；所有表启用 RLS；每次发布与回滚写入审计。
- 数据影响：同一环境同一制品只允许一个生效版本，由数据库唯一约束保证。
