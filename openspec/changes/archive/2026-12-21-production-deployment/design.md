# Design · 生产部署产物（Kubernetes）

## 决策表

| 决策点 | 选项 | 选定 | 理由 | 不选其他选项的原因 |
|---|---|---|---|---|
| 镜像构建方式 | 镜像内 `mvn package` / 先构建再打包 | **先构建再打包** | 本工程依赖 ontology-platform、agent-platform 的上游构件，干净的构建容器里没有它们 | 镜像内编译会在「找不到上游依赖」处失败，与代码质量无关，且镜像内容与门禁产物可能不一致 |
| 镜像用户 | root / 非 root | **非 root（10001）** | 容器被攻破时 root 的影响面大得多 | root 让一次逃逸直接变成节点级风险 |
| 根文件系统 | 可写 / 只读 | **只读 + emptyDir /tmp** | 运行期不应写文件系统 | 可写会让持久化恶意文件成为可能 |
| 副本数 | 1 / 2 | **2 + PDB** | 单副本在滚动发布与节点维护时必然中断 | 单副本无法满足零中断发布 |
| 滚动策略 | 默认 / `maxUnavailable: 0` | **`maxUnavailable: 0`** | 默认策略在资源紧张时先杀后起，会出现容量空窗 | 默认值在副本少时尤其危险 |
| 探针 | 只有 liveness / 三者齐全 | **startup + readiness + liveness** | JVM 冷启动可能超过 liveness 初始延迟，导致 CrashLoopBackOff | 缺 startup 会让慢启动被误判为死锁 |
| 配置与密钥 | 混在 ConfigMap / 分离 | **分离（Secret）** | ConfigMap 是明文且常被随手提交 | 混放会让密码进入 Git 历史，无法真正删除 |
| 数据库迁移 | 应用启动时建表 / 独立 Job | **独立 Job** | 迁移失败必须停在应用之前 | 启动时迁移失败会表现为「应用起来了但一半接口 500」 |
| 认证模式（生产基线） | demo / oidc | **oidc** | demo 不校验 IdP 令牌 | 生产用 demo 等于没有身份校验 |
| 网络策略 | 不配 / 默认拒绝 + 放行 | **默认拒绝** | 数据库端口不应对整个命名空间开放 | 不配时任一被攻破的 Pod 都能直连数据库，绕过全部应用层校验 |
| CORS 来源 | 通配符 / 显式列表 | **显式列表** | 通配符会让任意站点借用户浏览器调用写操作端点 | 与同源保护冲突 |
| 清单校验 | 人工检查 / 脚本 | **脚本** | 漏写探针或资源上限时 YAML 依然 apply 成功 | 人工检查无法在每次改动时复现 |

## 结构

```
deploy/
├── docker/
│   ├── Dockerfile.backend      运行镜像（只复制已验证 jar）
│   ├── Dockerfile.web         静态资源 + nginx
│   └── nginx.conf.template    同源代理 /api，透传会话头
└── k8s/
    ├── base/                 生产基线
    └── overlays/dev/         试点覆盖

scripts/validate-k8s.ps1        无集群也可执行的约束校验
```

## 为什么校验脚本要能被证明会失败

一个永远通过的检查等于没有检查。因此脚本实现后，用一个故意残缺的清单
（单副本、无探针、`latest` 镜像）验证它确实报出 13 项失败，再对真实清单跑到全绿。

## 为什么迁移 SQL 有第二份副本

Kustomize 默认禁止引用目录之外的文件（`LoadRestrictions`），
所以部署目录必须自带一份。两份一旦漂移，集群里执行的就不是测试过的那一份。
`MigrationsInSyncTest` 逐字节比对，并在文件集合上要求「不多不少」。

## 验证方式（没有集群时）

| 手段 | 能证明什么 |
|---|---|
| `kubectl kustomize` | YAML 结构合法、kustomize 引用可解析、overlay 覆盖生效 |
| `scripts/validate-k8s.ps1` | 探针、资源、非 root、副本数、PDB、OIDC、无明文密码、网络策略、优雅停机、无 latest |
| `docker build` + `docker run` | 镜像真的能启动并返回健康响应（已连真实数据库验证） |
| 容器内 `AGENTOS_IDP_MODE=oidc` 且缺配置 | 应用确实启动失败，而不是静默回退演示模式 |
| `MigrationsInSyncTest` | 部署用 SQL 与源码一致 |

不能证明的部分（需要真实集群）：Ingress 路由、TLS 签发、NetworkPolicy 是否被 CNI 执行、
StatefulSet 卷绑定。已在 README 的已知边界中明确写出。
