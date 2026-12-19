# ADR-0001 · agentos-platform 以独立工程存在，通过 Maven 依赖引用上游平台

- 状态：Accepted
- 日期：2026-12-19

## 背景

已有 `ontology-platform`（本体/业务语义）与 `agent-platform`（智能体底座）两个独立 Git 仓库，各自有 origin 与发布节奏。
要实现 AgentOS（五层架构 + 三大保障体系），需要一个新的集成面：跨平台的编排、A2A、A2UI、运营治理等能力。

## 决策

新建独立仓库 `agentos-platform`：

1. 不复制上游源码，通过 Maven 依赖引用（先把上游 `mvn install` 到本地仓库）。
2. 上游需要变更时，回到对应仓库提交变更，而不是在下游打补丁。
3. 跨平台的契约放在 `agentos-spi`，不塞进任一侧。
4. 所有新能力走 `spec-driven-flow-pro` 流程，OpenSpec 产物统一放 `agentos-platform/openspec/`。

## 备选方案

| 方案 | 取舍 |
|---|---|
| A. 独立仓库 + Maven 依赖（选定） | 边界清晰、可独立发布；需要维护版本矩阵，上游未发布时需本地 install |
| B. 合并进 ontology-platform | 破坏本体平台职责边界，两套模型/构建耦合，发布互相阻塞 |
| C. Git submodule 引入两个仓库 | 保留源码可见；子模块指针管理复杂，构建与 CI 易漂移 |
| D. 直接复制源码 | 短期最快；立刻形成双份维护，上游修复无法回流 |

## 后果

- 正向：职责边界清晰；上游可独立演进；下游可独立测试与发布。
- 负向：需要 `mvn install` 上游；跨仓变更要协调两个仓库的提交顺序。
- 约束：下游不得通过反射/内部实现绕过上游公开端口；只依赖稳定 API。

## 相关

- GLOSSARY.md
- ADR-0002 · 阶段 0 只做 Ontology↔Agent 语义桥
