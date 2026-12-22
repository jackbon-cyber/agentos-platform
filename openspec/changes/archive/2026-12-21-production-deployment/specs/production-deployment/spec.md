# production-deployment 规格增量

## ADDED Requirements

### Requirement: 应用必须以最小权限运行

容器 SHALL 以非 root 用户运行，SHALL 禁用权限提升并丢弃全部 capability。
文件系统 SHALL 为只读，可写目录 MUST 通过卷显式提供。

#### Scenario: 以 root 运行

- **WHEN** 部署的容器未声明 `runAsNonRoot`
- **THEN** 清单校验 MUST 失败

#### Scenario: 只读根文件系统

- **WHEN** 根文件系统为只读
- **THEN** 应用 MUST 仍能启动（临时目录由 emptyDir 提供）

### Requirement: 工作负载必须具备完整探针与资源边界

后端 Deployment SHALL 配置 startup、readiness、liveness 三种探针，指向幂等的健康端点，
并 SHALL 声明资源请求与上限。

#### Scenario: 缺少 startup 探针

- **WHEN** JVM 启动时间超过 liveness 的初始延迟
- **THEN** 缺少 startup 探针会导致反复重启
- **AND** 因此清单 MUST 包含 startup 探针

### Requirement: 生产部署必须多副本且可中断

生产基线 SHALL 至少两个后端副本，SHALL 配置 PodDisruptionBudget，
SHALL 使用 `maxUnavailable: 0` 的滚动策略与优雅停机宽限期。

#### Scenario: 节点维护

- **WHEN** 节点被排空
- **THEN** PDB MUST 保证至少一个后端副本可用

#### Scenario: 滚动发布

- **WHEN** 发布新版本
- **THEN** 新副本就绪前 MUST NOT 减少现有可用副本

### Requirement: 密钥不得进入清单或镜像

数据库密码等敏感值 SHALL 来自 Secret，由部署方从密钥管理注入。
仓库中 MUST 只包含示例占位值。

#### Scenario: 清单含真实密码

- **WHEN** 清单中出现非占位符的明文密码
- **THEN** 校验 MUST 失败

### Requirement: 数据库迁移必须是部署前的独立步骤

迁移 SHALL 由独立 Job 执行，并在应用滚动更新之前完成。
应用 MUST NOT 在启动时隐式迁移。

#### Scenario: 迁移失败

- **WHEN** 迁移 Job 失败
- **THEN** 应用 MUST NOT 被更新

#### Scenario: 迁移脚本副本一致性

- **WHEN** 部署目录中的迁移 SQL 与源码不一致
- **THEN** 构建 MUST 失败（由测试守护）

### Requirement: 生产认证模式必须为 OIDC

生产基线 SHALL 使用 `oidc` 模式。健康检查返回的模式 SHALL 可被运维核查。

#### Scenario: 生产误用演示模式

- **WHEN** 健康端点返回的 `idpMode` 包含 `DEMO`
- **THEN** 该部署 MUST 被视为未完成身份接入

### Requirement: 网络访问必须默认拒绝

命名空间 SHALL 配置默认拒绝入站策略，数据库 SHALL 只接受来自后端与迁移 Job 的连接。

#### Scenario: 其他 Pod 直连数据库

- **WHEN** 非后端 Pod 尝试连接数据库端口
- **THEN** 网络策略 MUST 阻止

#### Scenario: 迁移 Job 直连数据库

- **WHEN** 带 `app: agentos-migrate` 标签的迁移 Pod 连接数据库端口
- **THEN** 网络策略 MUST 放行
- **AND** 连接 MUST 成功（可由 `pg_isready` 等工具验证）

#### Scenario: CNI 不支持策略

- **WHEN** 集群 CNI 不支持 NetworkPolicy
- **THEN** 策略会被静默忽略
- **AND** 部署文档 MUST 声明该前提并要求人工确认

### Requirement: 部署产物必须可离线校验

系统 SHALL 提供一个在没有集群时也能执行的校验，覆盖探针、资源、权限、副本、密钥、网络策略与镜像标签。

#### Scenario: 校验必须能失败

- **WHEN** 用一个故意残缺的清单运行校验
- **THEN** 校验 MUST 报告失败并非零退出
