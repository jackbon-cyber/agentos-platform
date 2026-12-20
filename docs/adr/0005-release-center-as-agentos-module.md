# ADR 0005：制品发布中心作为 agentos 的独立模块

- 状态：已接受
- 日期：2026-12-20

## 背景

评估报告（`docs/FDE_LANDING_ASSESSMENT.md`）确认三个仓库都没有制品版本、环境发布、灰度与回滚的实现：

```
git grep -n "class .*\(Release\|Publish\|Rollback\|VersionManifest\)" -- "*.java"
→ 只有 agent-platform 测试中的 AssemblyFailureRollbackTest（装配失败回滚，非发布回滚）
```

`agent-platform` 提供的是 `ArtifactRepository`（制品存取），不是发布管理。缺少它的后果是：本体模型、Agent 配置、Action 定义、Policy 一旦变更，既无法灰度也无法回滚，生产事故只能人工恢复。

## 决策

在 `agentos-platform` 内新增 Maven 模块 `agentos-release-center`：

- 制品版本、环境、发布记录、回滚都落在该模块；
- `agentos-app` 只新增路由与装配（`ReleaseController`）；
- 前端在 `agentos-studio-web` 内新增工作台页面；
- 制品内容的存储复用上游 `ArtifactRepository`，不另建。

## 理由

- 发布管理是控制面职责，跨越 ontology 与 agent 两个上游，任何单一上游都不该承载。
- 独立模块可独立测试与演进，不与应用入口耦合。
- 复用已有 `ArtifactRepository` 接口，避免第二套制品存储。

## 后果

- `agentos-spi` 新增 DTO（纯新增，向后兼容）。
- 新增数据库迁移 `V5__release.sql`，沿用 RLS 与 `tenant_id` 前缀约定。
- 同一环境同一制品必须保证“只有一个生效版本”，由数据库唯一约束保证，而不是应用层先查后写。

## 不选择的方案的原因

- **新建独立工程**：会复制构建、鉴权、租户会话、审计与前端，形成平行的第二套平台。
- **并入 ontology-platform 或 agent-platform**：破坏上游单一职责，且上游是 Maven 构件依赖，不应反向承载控制面。
- **塞进 agentos-app**：`agentos-app` 已是 REST 装配层，塞入业务逻辑会破坏分层。
