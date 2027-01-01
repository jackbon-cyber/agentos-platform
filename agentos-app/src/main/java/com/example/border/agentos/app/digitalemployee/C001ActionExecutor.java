// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\C001ActionExecutor.java
package com.example.border.agentos.app.digitalemployee;

import java.util.Map;
import java.util.Optional;

/**
 * C001 客户域动作执行端口：资格判定与 ChangeLevel 执行由 ontology-platform 权威实现。
 *
 * <p>为什么抽象为端口：组合根不复制 VIP 规则，只通过 HTTP 网关调用客户 VIP 域，
 * 单元测试可注入确定性桩验证九步编排与四分支。
 */
public interface C001ActionExecutor {

  /**
   * 调用客户 VIP 资格函数。
   *
   * @param tenantId 已认证租户
   * @param customerAttributes 客户属性
   * @return 资格判定结果
   */
  Map<String, Object> assessEligibility(String tenantId, Map<String, Object> customerAttributes);

  /**
   * 执行 ChangeLevel 并同步 CRM 桩。
   *
   * @param tenantId 已认证租户
   * @param customerCode 客户编号
   * @param idempotencyKey 幂等键
   * @param approvalRequired 是否需要审批
   * @param approvalGranted 是否已审批通过
   * @return 动作结果，含 crmSyncedLevel
   */
  Map<String, Object> executeChangeLevel(
      String tenantId, String customerCode, String idempotencyKey,
      boolean approvalRequired, boolean approvalGranted);

  /**
   * 执行 ChangeLevel 并可模拟 CRM 同步写错目标等级（真实不一致场景）。
   *
   * <p>为什么需要该参数：后置校验分支必须能构造「动作返回成功但下游状态不符」的
   * 真实不一致，而非由校验方自写状态再自证。默认实现忽略该标志（兼容既有桩）。
   *
   * @param tenantId 已认证租户
   * @param customerCode 客户编号
   * @param idempotencyKey 幂等键
   * @param approvalRequired 是否需要审批
   * @param approvalGranted 是否已审批通过
   * @param simulateCrmDesync 是否模拟 CRM 同步到错误等级
   * @return 动作结果，含 crmSyncedLevel（同步桩实际写入值）
   */
  default Map<String, Object> executeChangeLevel(
      String tenantId, String customerCode, String idempotencyKey,
      boolean approvalRequired, boolean approvalGranted, boolean simulateCrmDesync) {
    return executeChangeLevel(tenantId, customerCode, idempotencyKey,
        approvalRequired, approvalGranted);
  }

  /**
   * 独立回读 CRM 同步后的客户等级。
   *
   * <p>为什么独立于动作返回值：动作返回成功不代表下游状态正确，后置校验必须
   * 另行查询权威状态源。默认实现为空（未实现独立回读的桩）。
   *
   * @param tenantId 已认证租户
   * @param customerCode 客户编号
   * @return CRM 中实际同步等级；从未同步时为空
   */
  default Optional<String> readCrmSyncedLevel(String tenantId, String customerCode) {
    return Optional.empty();
  }
}
