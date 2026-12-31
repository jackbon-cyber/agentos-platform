// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\C001ActionExecutor.java
package com.example.border.agentos.app.digitalemployee;

import java.util.Map;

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
}
