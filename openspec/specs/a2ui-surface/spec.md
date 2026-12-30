# a2ui-surface Specification

## Purpose
定义 A2UI 界面表面的声明式组件白名单与安全边界：界面只允许白名单内的声明式组件，禁止携带脚本、事件处理器或任意 HTML，确保远端产出的界面可安全渲染且不可执行任意代码。

## Requirements

### Requirement: 界面组件必须限定在类型白名单内

UI 表面 SHALL 只包含白名单内的组件类型；未知类型 MUST 被拒绝，MUST NOT 被「尽力渲染」。

#### Scenario: 合法组件类型

- **WHEN** 表面包含 `TEXT`、`TABLE`、`CHOICE` 等白名单类型
- **THEN** 校验 MUST 通过

#### Scenario: 未知组件类型

- **WHEN** 表面包含 `SCRIPT` 或任何不在白名单中的类型
- **THEN** 校验 MUST 失败
- **AND** 错误 MUST 指明该类型

### Requirement: 组件不得携带可执行内容

组件 SHALL 只包含声明式的数据字段；MUST NOT 携带脚本、内联事件处理器或任意 HTML。

#### Scenario: 文本中含 HTML 标签

- **WHEN** 文本组件的内容包含 `<script>` 标签
- **THEN** 校验 MUST 失败

#### Scenario: 属性键为事件处理器

- **WHEN** 组件属性包含以 `on` 开头的键（如 `onclick`）
- **THEN** 校验 MUST 失败

### Requirement: 每个表面必须有唯一标识与根组件

表面 SHALL 声明标识、标题与至少一个组件；组件标识在表面内 MUST 唯一。

#### Scenario: 表面标识为空

- **WHEN** 表面标识为空白
- **THEN** 构造 MUST 失败并指明字段

#### Scenario: 组件标识重复

- **WHEN** 同一表面包含两个相同标识的组件
- **THEN** 校验 MUST 失败并指明重复标识

#### Scenario: 空表面

- **WHEN** 组件列表为空
- **THEN** 校验 MUST 失败

### Requirement: 渲染必须按组件类型分派

渲染器 SHALL 按组件类型生成对应的视图描述；未知类型 MUST 抛出异常而不是静默跳过。

#### Scenario: 表格组件渲染

- **WHEN** 渲染一个 `TABLE` 组件（含列名与行数据）
- **THEN** 输出 MUST 包含列名与每一行

#### Scenario: 未知类型渲染

- **WHEN** 渲染器收到未知类型
- **THEN** MUST 抛出异常

### Requirement: 校验必须可通过 REST 调用

系统 SHALL 提供 `POST /api/agentos/ui/surfaces/validate`，已认证调用方提交表面后返回是否合法及问题列表。

#### Scenario: 合法表面

- **WHEN** 已认证调用方提交合法表面
- **THEN** MUST 返回 200 且 `valid` 为 `true`

#### Scenario: 非法表面

- **WHEN** 已认证调用方提交含未知类型的表面
- **THEN** MUST 返回 200 且 `valid` 为 `false`
- **AND** MUST 返回至少一条问题说明

#### Scenario: 未认证

- **WHEN** 请求未携带会话
- **THEN** MUST 返回 401
