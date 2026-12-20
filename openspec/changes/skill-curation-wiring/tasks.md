# Tasks · 技能策展装配

## 依赖关系

```
T1 ─► T2 ─► T3 ─► T4 ─► T5
```

## 1. 技能表与仓库

- [x] 1.1 迁移 `V3__skill.sql`：`agentos.agent_skill`（含 `tenant_id`、时间戳、授权）
- [x] 1.2 `DataSourceSkillConnectionProvider` 复用应用数据源
- [x] 1.3 注册 `JdbcSkillRepository`，自定义查询读 `agentos.agent_skill`
- [x] 1.4 单元测试：正常加载；空内容跳过；查询失败抛异常

## 2. 能力装配

- [x] 2.1 `SkillCapabilityConfiguration`，`@ConditionalOnProperty(agentos.skill.enabled)`
- [x] 2.2 注册 `SkillRepositoryRegistry`、`SkillScannerRegistry`、`SkillCapability`
- [x] 2.3 配置项：`max-skills`、`on-source-failure`、`require-approval`、`unused-threshold-days`
- [x] 2.4 参数校验：`max-skills > 0`

## 3. 装配测试

- [x] 3.1 默认关闭：上下文中无 `SkillCapability` Bean
- [x] 3.2 启用：能力与两个注册表齐全
- [x] 3.3 非法参数：启动失败并指明参数

## 4. 安全与策展

- [x] 4.1 扫描器测试：安全内容通过；提示注入/危险命令不通过
- [x] 4.2 晋升测试：需审批时未审批不生效；审批后状态为已批准
- [x] 4.3 晋升记录可查询

## 5. 用量与回归

- [x] 5.1 用量计数；闲置识别
- [x] 5.2 全量后端测试通过
- [x] 5.3 文档（MODULES）同步并推送
