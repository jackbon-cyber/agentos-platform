# workbench Specification

## Purpose
TBD - created by archiving change fde-workbench. Update Purpose after archive.

## Requirements

### Requirement: 工作台必须把八大工作区作为一等导航单元

工作台 SHALL 提供八个工作区入口：Ontology Studio、Integration Hub、Agent Studio、Action Studio、Evaluation Lab、Governance Center、Release Center、Observability。

#### Scenario: 八个工作区全部可见

- **WHEN** 已登录用户进入工作台
- **THEN** 导航 MUST 包含全部八个工作区名称

#### Scenario: 切换工作区

- **WHEN** 点击某一工作区
- **THEN** 内容区 MUST 只渲染该工作区的内容
- **AND** 该工作区 MUST 处于选中态

### Requirement: 每个工作区必须说明其数据来源的真实情况

工作区页面 SHALL 只展示后端真实支持的能力；后端未提供端点的工作区 MUST 显示「不可用」及原因，MUST NOT 展示伪造数据。

#### Scenario: 已有后端支持的工作区

- **WHEN** 打开 Release Center
- **THEN** MUST 展示来自真实端点的版本与发布记录

#### Scenario: 缺少后端支持的工作区

- **WHEN** 打开 Integration Hub 或 Evaluation Lab
- **THEN** MUST 显示不可用提示与原因
- **AND** MUST NOT 渲染任何示例数据表格

### Requirement: 工作区必须显示当前主体与环境

工作台 SHALL 在页头展示当前登录用户、Workspace 与后端健康状态。

#### Scenario: 后端不可达

- **WHEN** 健康检查请求失败
- **THEN** 页头 MUST 显示非正常状态
- **AND** MUST NOT 显示为「正常」

### Requirement: 不可用不是空白

任何请求失败 MUST 展示错误码与可读消息。

#### Scenario: 审计检索失败

- **WHEN** 审计端点返回错误
- **THEN** Observability 工作区 MUST 展示错误码与消息
- **AND** MUST NOT 展示空表格冒充「没有记录」
