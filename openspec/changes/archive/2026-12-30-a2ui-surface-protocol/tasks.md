# Tasks · A2UI 界面描述协议

## 依赖关系

```
T1 ─► T2 ─► T3 ─┬─► T4
                └─► T5
```

## 1. SPI 契约

- [x] 1.1 `UiComponentType` 枚举白名单（TEXT、TABLE、CHOICE、STATUS）
- [x] 1.2 `UiComponent`：标识、类型、属性映射；不可变
- [x] 1.3 `UiSurface`：标识、标题、组件列表；不可变
- [x] 1.4 单元测试：合法构造；空标识；不可变

## 2. 校验

- [x] 2.1 `UiSurfaceValidator`：空表面、重复组件标识、未知类型、脚本内容、事件处理器键
- [x] 2.2 问题列表带具体位置（组件标识或字段）
- [x] 2.3 单元测试：每条规则一正一反

## 3. 渲染

- [x] 3.1 `UiSurfaceRenderer`：按类型分派为视图描述
- [x] 3.2 表格组件输出列名与行
- [x] 3.3 未知类型抛异常
- [x] 3.4 单元测试：各类型渲染；未知类型

## 4. REST 端点

- [x] 4.1 `UiSurfaceController`：`POST /api/agentos/ui/surfaces/validate`
- [x] 4.2 返回 `{valid, issues}`
- [x] 4.3 单元测试：合法、非法、空体

## 5. 前端与认证

- [x] 5.1 `SurfaceRenderer` 组件：按类型渲染，文本作为文本节点
- [x] 5.2 前端单元测试：各类型渲染；未知类型不渲染内容
- [x] 5.3 端到端测试：未认证返回 401
- [x] 5.4 全量测试通过（后端 + 前端）
- [x] 5.5 文档同步并推送
