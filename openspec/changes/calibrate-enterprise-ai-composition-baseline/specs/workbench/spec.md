# Spec Delta

## MODIFIED Requirements

### Requirement: 每个工作区必须说明其数据来源的真实情况

工作区页面 SHALL 只展示后端真实支持的能力；后端未提供端点的工作区 MUST 显示「不可用」及原因，MUST NOT 展示伪造数据。Integration Hub 与 Evaluation Lab 已由真实后端端点支持，SHALL 展示其真实返回数据。

#### Scenario: 已有后端支持的工作区

- **WHEN** 打开 Release Center、Integration Hub 或 Evaluation Lab
- **THEN** MUST 展示来自真实端点的版本、连接器或评估运行记录

#### Scenario: 缺少后端支持的工作区

- **WHEN** 打开后端未提供端点的工作区
- **THEN** MUST 显示不可用提示与原因
- **AND** MUST NOT 渲染任何示例数据表格
