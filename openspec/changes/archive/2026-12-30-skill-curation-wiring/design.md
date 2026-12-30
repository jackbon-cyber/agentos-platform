# Design · 技能策展装配

## 上下文

上游已提供技能栈的全部机制：仓库适配器（file/git/jdbc）、扫描器、仓库与扫描器注册表、策展服务（晋升/审批）、用量追踪器以及 `SkillCapability`。AgentOS 仓库中尚无任何技能装配。

缺口是三个宿主侧决定：技能从哪加载、哪些 Bean 进上下文、默认开关是什么。

## 决策

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 是否自建技能抽象 | 自建 / 复用上游 | 复用上游 | 上游已有仓库、扫描、策展、用量全套机制 | 自建会分裂技能语义，且要自行维护审批与闲置识别 |
| 技能来源 | 上游默认 `agent_skill` / AgentOS 自有表 | `agentos.agent_skill` | AgentOS 的数据都在 `agentos` schema 下，权限与 RLS 统一 | 跨 schema 读取会绕过既有的授权与备份策略 |
| 空内容处理 | 生成空技能 / 跳过 | 跳过 | 空技能会占用上下文预算却不提供任何信息 | 空内容注入模型上下文只会增加噪声 |
| 查询失败 | 返回空列表 / 抛异常 | 抛异常 | 返回空列表会让「配置错了」表现为「没有技能」 | 掩盖错误的失败最难排查 |
| 安全扫描 | 关闭 / 默认开启 | 默认开启 | 技能内容直接进入模型上下文，是不可信输入 | 关闭扫描等于让提示注入直达模型 |
| 自动晋升 | 自动 / 审批 | 审批（可配置） | 技能会影响模型行为，必须有人对变更负责 | 自动晋升会让一次注入永久生效 |
| 默认开关 | 开 / 关 | 关 | 与记忆一致：能力默认不启用，由部署方显式开启 | 默认开启会让未准备数据库的部署启动失败 |
| 装配方式 | 直接 new / 条件化 Bean | 条件化 Bean | 关闭必须「真的不存在」，否则会被误注入 | 「存在但不用」会被其他组件拿到 |

## 结构

```
agentos-app
  db/migration/V3__skill.sql
      CREATE TABLE agentos.agent_skill (skill_id PK, skill_name, skill_description,
        skill_content, tenant_id, created_at, updated_at)

  config/SkillCapabilityConfiguration        // @ConditionalOnProperty(agentos.skill.enabled)
      DataSourceSkillConnectionProvider       // 复用应用数据源
      SkillRepositoryRegistry                 // 注册 JdbcSkillRepository(自定义查询读 agentos.agent_skill)
      SkillScannerRegistry                    // 注册 BuiltinSkillScanner 为部署默认
      SkillCapability                         // 组合上述依赖
```

## 关键取舍

- **自定义查询而非默认查询**：上游 `DEFAULT_QUERY` 读 `agent_skill`，在 AgentOS 中该表不存在；沿用会得到「表不存在」而非「技能为空」，反而更难排查。
- **连接提供者复用应用数据源**：技能表与业务表同库，独立连接池只会增加配置面。
- **审批默认开启**：技能改变模型行为，默认允许无人审批地晋升风险更大。

## 风险

| 风险 | 处置 |
|---|---|
| 技能内容含提示注入 | 安全扫描默认开启；不通过则不晋升 |
| 数据库不可用时启动失败 | 仓库懒加载，失败在加载时抛出而非启动时；默认关闭 |
| 技能表跨租户读取 | 表带 `tenant_id` 列并沿用既有 RLS 约定 |
| 闲置技能持续占用上下文 | 用量追踪 + `max-skills` 上限 + 闲置识别 |

## 验收

- 仓库：正常加载、空内容跳过、查询失败抛异常。
- 装配：默认关闭无 Bean；启用后能力与注册表齐全；非法参数启动失败。
- 安全：危险内容扫描不通过且不能晋升。
- 策展：需审批时未审批不生效；审批后可查晋升记录。
- 用量：计数正确；闲置可识别。
