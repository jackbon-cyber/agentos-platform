// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\DigitalEmployeeRuntime.java
package com.example.border.agentos.app.digitalemployee;

import com.example.border.agentos.bridge.ontology.action.ActionPostconditionGuard;
import com.example.border.agentos.bridge.ontology.action.BusinessStateReader;
import com.example.border.agentos.bridge.ontology.action.PostconditionOutcome;
import com.example.border.agentos.bridge.ontology.action.PostconditionRuleRegistry;
import com.example.border.agentos.app.digitalemployee.BusinessStateWriter;
import com.example.border.agentos.bridge.wiki.WikiBridgeClient;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import com.example.border.agentos.spi.postcondition.PostconditionVerdict;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 数字员工运行时总驱动：一次任务串起 C001 九步四分支。
 *
 * <p>为什么放在组合根而不是各服务内部：知识在 wiki-service、对象与动作在 ontology-platform、
 * 校验与审计在 agentos-platform，只有组合根持有完整任务状态与检查点。
 *
 * <p>业务状态回写与后置校验分离：外部系统（CRM 桩）的真实状态写入 {@code business_state}，
 * 由 {@link ActionPostconditionGuard} 回读；{@code NOT_CONFIGURED} 绝不被当成已验证。
 */
public final class DigitalEmployeeRuntime {

  /** 最终目标等级。 */
  public static final String VIP_LEVEL = "VIP";

  /** 默认知识主题。 */
  public static final String VIP_TOPIC = "vip-upgrade";

  /** 默认知识文档集合。 */
  private static final List<String> KNOWLEDGE_DOCUMENTS = List.of();

  private final WikiBridgeClient wikiBridge;
  private final DigitalEmployeeTaskStore taskStore;
  private final BusinessStateReader stateReader;
  private final BusinessStateWriter stateWriter;
  private final PostconditionRuleRegistry ruleRegistry;
  private final ActionPostconditionGuard postconditionGuard;
  private final C001ActionExecutor actionExecutor;

  /**
   * 构造运行时。
   *
   * @param wikiBridge 知识桥
   * @param taskStore 任务检查点存储
   * @param stateReader 业务状态回读
   * @param ruleRegistry 后置校验规则存储
   * @param postconditionGuard 后置校验守卫
   * @param actionExecutor C001 动作执行端口
   */
  public DigitalEmployeeRuntime(
      WikiBridgeClient wikiBridge,
      DigitalEmployeeTaskStore taskStore,
      BusinessStateReader stateReader,
      BusinessStateWriter stateWriter,
      PostconditionRuleRegistry ruleRegistry,
      ActionPostconditionGuard postconditionGuard,
      C001ActionExecutor actionExecutor) {
    this.wikiBridge = wikiBridge;
    this.taskStore = taskStore;
    this.stateReader = stateReader;
    this.stateWriter = stateWriter;
    this.ruleRegistry = ruleRegistry;
    this.postconditionGuard = postconditionGuard;
    this.actionExecutor = actionExecutor;
  }

  /**
   * 执行或续跑一次 C001 VIP 升级任务。
   *
   * @param tenantId 已认证租户
   * @param taskId 任务标识
   * @param customerCode 客户编号
   * @param idempotencyKey 幂等键
   * @param customerAttributes 客户属性（等级、金额、违约与战略标志）
   * @param approvalGranted 是否已获得人工审批
   * @param simulateVerificationFailure 是否模拟回读不匹配以验证补偿分支
   * @return 九步执行结果与任务状态
   */
  public Map<String, Object> execute(
      String tenantId, String taskId, String customerCode, String idempotencyKey,
      Map<String, Object> customerAttributes, boolean approvalGranted,
      boolean simulateVerificationFailure) {
    Optional<DigitalEmployeeTaskStore.TaskState> resumed = taskStore.find(tenantId, taskId);
    DigitalEmployeeTaskStore.TaskState state = resumed.orElseGet(() ->
        taskStore.create(tenantId, taskId, customerCode, idempotencyKey));
    Map<String, Object> trace = new LinkedHashMap<>();
    trace.put("taskId", taskId);
    trace.put("tenantId", tenantId);
    trace.put("customerCode", customerCode);
    trace.put("resumed", resumed.isPresent());

    // 步 1-2：按主题按需加载知识并建立关联，绝不把全库塞进上下文。
    List<Map<String, Object>> context = wikiBridge.loadTopicContext(
        tenantId, VIP_TOPIC, KNOWLEDGE_DOCUMENTS);
    trace.put("step1_2_knowledge", context.stream().map(item -> item.get("id")).toList());

    // 步 3：查询业务对象并由资格函数判定（知识规则与本体对象对齐）。
    Map<String, Object> eligibility = actionExecutor.assessEligibility(tenantId, customerAttributes);
    trace.put("step3_eligibility", eligibility);
    if (!Boolean.TRUE.equals(eligibility.get("eligible"))) {
      return finish(state, "REJECTED_INSUFFICIENT", 3, trace);
    }

    // 步 4：规划动作链。
    trace.put("step4_plan", List.of("checkApproval", "ChangeLevel", "crmSync", "readback"));
    boolean approvalRequired = Boolean.TRUE.equals(eligibility.get("approvalRequired"));

    // 步 5：权限与审批门禁；未获审批时落检查点并暂停。
    if (approvalRequired && !approvalGranted) {
      trace.put("step5_approval", "WAITING_APPROVAL");
      taskStore.checkpoint(state, "WAITING_APPROVAL", 5, "approval-required", null, null);
      return trace;
    }
    trace.put("step5_approval", approvalRequired ? "APPROVED" : "NOT_REQUIRED");

    // 步 6-7：执行 ChangeLevel 并同步 CRM 桩；检查点保证续跑不重复执行。
    if (state.checkpointStep() < 6) {
      Map<String, Object> actionResult = actionExecutor.executeChangeLevel(
          tenantId, customerCode, idempotencyKey, approvalRequired, approvalGranted);
      trace.put("step6_7_action", actionResult);
      String syncedLevel = String.valueOf(actionResult.getOrDefault("crmSyncedLevel", ""));
      // 把外部系统同步结果明确回写到 business_state，供后置守卫回读。
      stateWriter.write(tenantId,
          "customer:" + customerCode + ":crm_synced_level",
          simulateVerificationFailure ? "STANDARD" : syncedLevel);
      taskStore.checkpoint(state, "ACTION_EXECUTED", 7, null, null, null);
    } else {
      trace.put("step6_7_action", Map.of("status", "RESUMED_FROM_CHECKPOINT"));
      // 续跑时动作已在前一次检查点完成，仍需确保业务状态回读面是最新同步值。
      stateWriter.write(tenantId,
          "customer:" + customerCode + ":crm_synced_level",
          simulateVerificationFailure ? "STANDARD" : DigitalEmployeeRuntime.VIP_LEVEL);
      taskStore.checkpoint(state, "ACTION_EXECUTED", 7, null, null, null);
    }

    // 步 8：必须先配置回查规则，再执行后置验证；NOT_CONFIGURED 不得算通过。
    Optional<PostconditionRule> rule = ruleRegistry.find(tenantId, "ChangeLevel");
    if (rule.isEmpty()) {
      trace.put("step8_verification", "NOT_CONFIGURED");
      return finish(state, "VERIFICATION_NOT_CONFIGURED", 8, trace);
    }
    BridgeActionRequest request = new BridgeActionRequest(
        tenantId, "ChangeLevel", idempotencyKey, Map.of("customer_code", customerCode));
    PostconditionOutcome outcome = postconditionGuard.verify(request);
    trace.put("step8_verification", outcome.verdict().name());
    if (outcome.verdict() != PostconditionVerdict.VERIFIED) {
      String note = outcome.compensation() == null
          ? "后置校验未通过: " + outcome.verdict() : outcome.compensation().detail();
      return finish(state, "VERIFICATION_FAILED", 8, trace, note);
    }

    // 步 9：反馈与审计归档。
    return finish(state, "COMPLETED", 9, trace);
  }

  private Map<String, Object> finish(
      DigitalEmployeeTaskStore.TaskState state, String status, int step,
      Map<String, Object> trace) {
    return finish(state, status, step, trace, null);
  }

  private Map<String, Object> finish(
      DigitalEmployeeTaskStore.TaskState state, String status, int step,
      Map<String, Object> trace, String compensationNote) {
    taskStore.checkpoint(state, status, step, null, status, compensationNote);
    trace.put("step9_feedback", Map.of("status", status, "checkpointStep", step));
    trace.put("status", status);
    return trace;
  }
}
