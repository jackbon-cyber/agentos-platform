# Spec Delta

## Purpose

Define the authoritative baseline, staged roadmap, composition scope, and backward-compatibility guardrails for assembling the six-layer enterprise AI architecture across existing repositories.

## ADDED Requirements

### Requirement: 六层组合基线必须按代码证据标注完成度

系统文档 SHALL 给出六层逐层完成度与阶段目标，MUST NOT 将通用引擎成熟度表述为特定业务贯通完成度，并 SHALL 明确区分平台引擎与目标客户域内容。

#### Scenario: 基线声明与复核结论一致

- **WHEN** 读者查阅 `docs/ENTERPRISE_AI_COMPOSITION.md` 的完成度表
- **THEN** 文档 MUST 标注按六层贯通口径约 50–55% 存量、45–50% 待建
- **AND** MUST 标注第③层目标客户域 0%、第⑤层回查规则与业务状态回写待配置

### Requirement: 组合落地必须遵守向后兼容门禁

跨仓变更 SHALL 只采用增量方式；既有 HTTP 端点、HMAC 签名算法、MCP 标准工具集与数据库迁移 MUST NOT 就地修改或删除，新能力 SHALL 使用独立路径、独立目录或配置开关。

#### Scenario: 新增客户域本体

- **WHEN** 阶段 1 新增客户 VIP 域本体包
- **THEN** 该包 MUST 位于独立目录且默认不激活
- **AND** 仓库根边检域本体与既有引用一致性断言 MUST 保持不变

#### Scenario: 新增 markdown-first 摄入

- **WHEN** 阶段 1 在 wiki-service 新增 markdown-first 摄入模块
- **THEN** 新端点 MUST 使用独立路径前缀
- **AND** 既有 `/api/wiki/**` 契约与 `AGENTS.md` 主版本 MUST 保持不变

### Requirement: 组合入口与纳入范畴必须显式声明

权威文档 SHALL 指定唯一外部入口与组合根，并列出纳入核心栈、可选 profile 与明确排除的在途工作，方便后续部署与使用。

#### Scenario: 查询纳入范畴

- **WHEN** 运维或开发者按组合文档部署系统
- **THEN** 文档 MUST 指定 `agentos-platform` 为唯一对外入口与组合根
- **AND** MUST 列出核心常驻服务、可选 profile 服务与排除项（含 `multi-agent-platform` 未提交 GraphHarness 文件）
