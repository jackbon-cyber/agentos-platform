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
import io.github.itaudio.agentplatform.spi.planning.ExecutionPlan;
import io.github.itaudio.agentplatform.spi.planning.Planner;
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

  /** 默认知识文档集合：真实 VIP 资格规则（frontmatter topics=vip-upgrade，Wiki 按主题加载）。 */
  private static final List<String> KNOWLEDGE_DOCUMENTS = List.of(
      "---\n"
          + "id: vip-eligibility-rules\n"
          + "title: VIP 升级资格规则\n"
          + "type: rule\n"
          + "owner: customer-vip-ops\n"
          + "topics:\n"
          + "- vip-upgrade\n"
          + "links:\n"
          + "- vip-approval-policy\n"
          + "---\n"
          + "# VIP 升级资格规则\n\n"
          + "年订单金额达到 100000 且无重大未决违约可升级 VIP；"
          + "战略客户或年订单金额超过 500000 需经人工审批。\n");

  private final WikiBridgeClient wikiBridge;
  private final DigitalEmployeeTaskStore taskStore;
  private final BusinessStateReader stateReader;
  private final BusinessStateWriter stateWriter;
  private final PostconditionRuleRegistry ruleRegistry;
  private final ActionPostconditionGuard postconditionGuard;
  private final C001ActionExecutor actionExecutor;
  private final Planner planner;
  private final RolePackCatalog rolePackCatalog;
  private final DigitalEmployeeRolePack rolePack;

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
    this(wikiBridge, taskStore, stateReader, stateWriter, ruleRegistry, postconditionGuard,
        actionExecutor, new SemanticPlanner(), new RolePackCatalog(), null);
  }

  /**
   * 构造运行时（P1：语义规划 + 岗位包门禁）。
   *
   * @param planner 规划端口（为空回退语义规划器）
   * @param rolePackCatalog 岗位包目录（为空回退默认目录）
   * @param rolePack 默认岗位包（为空则不启用岗位门禁，保持阶段 1 行为）
   */
  public DigitalEmployeeRuntime(
      WikiBridgeClient wikiBridge,
      DigitalEmployeeTaskStore taskStore,
      BusinessStateReader stateReader,
      BusinessStateWriter stateWriter,
      PostconditionRuleRegistry ruleRegistry,
      ActionPostconditionGuard postconditionGuard,
      C001ActionExecutor actionExecutor,
      Planner planner,
      RolePackCatalog rolePackCatalog,
      DigitalEmployeeRolePack rolePack) {
    this.wikiBridge = wikiBridge;
    this.taskStore = taskStore;
    this.stateReader = stateReader;
    this.stateWriter = stateWriter;
    this.ruleRegistry = ruleRegistry;
    this.postconditionGuard = postconditionGuard;
    this.actionExecutor = actionExecutor;
    this.planner = planner == null ? new SemanticPlanner() : planner;
    this.rolePackCatalog = rolePackCatalog == null ? new RolePackCatalog() : rolePackCatalog;
    this.rolePack = rolePack;
  }

  /** 当前规划器。 @return planner */
  public Planner planner() { return planner; }

  /** 岗位包目录。 @return catalog */
  public RolePackCatalog rolePackCatalog() { return rolePackCatalog; }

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

    // 步 4：经 Planner 端口规划动作链（P1 语义规划；未知目标回退模板计划）。
    ExecutionPlan plan = planner.plan(new Planner.PlanRequest(
        tenantId, taskId, idempotencyKey,
        "VIP upgrade for customer " + customerCode, List.of()));
    trace.put("step4_plan", plan.stepIds());
    trace.put("step4_plan_id", plan.planId());
    boolean eligibilityApproval = Boolean.TRUE.equals(eligibility.get("approvalRequired"));

    // 步 5：岗位包权限 + 自主等级审批门禁；未获审批时落检查点并暂停。
    if (rolePack != null && !rolePack.authorizes("ChangeLevel")) {
      trace.put("step5_approval", "DENIED_ROLE_PACK");
      return finish(state, "REJECTED_ROLE_PACK", 5, trace, "岗位包未授权 ChangeLevel");
    }
    boolean approvalRequired = rolePack != null
        ? rolePack.requiresApproval(eligibilityApproval) : eligibilityApproval;
    if (approvalRequired && !approvalGranted) {
      trace.put("step5_approval", "WAITING_APPROVAL");
      taskStore.checkpoint(state, "WAITING_APPROVAL", 5, "approval-required", null, null);
      return trace;
    }
    trace.put("step5_approval", approvalRequired ? "APPROVED" : "NOT_REQUIRED");

    // 步 6-7：执行 ChangeLevel 并同步 CRM；检查点保证续跑不重复执行。
    // 严格校验：business_state 的值必须来自对 Ontology CRM 的独立回读，
    // 不得直接取动作返回值自写自证（动作成功 != 下游状态正确）。
    String stateKey = "customer:" + customerCode + ":crm_synced_level";
    if (state.checkpointStep() < 6) {
      Map<String, Object> actionResult = actionExecutor.executeChangeLevel(
          tenantId, customerCode, idempotencyKey, approvalRequired, approvalGranted,
          simulateVerificationFailure);
      trace.put("step6_7_action", actionResult);
      Optional<String> readBack = actionExecutor.readCrmSyncedLevel(tenantId, customerCode);
      trace.put("step7_crm_readback", readBack.orElse(""));
      readBack.ifPresent(level -> stateWriter.write(tenantId, stateKey, level));
      taskStore.checkpoint(state, "ACTION_EXECUTED", 7, null, null, null);
    } else {
      trace.put("step6_7_action", Map.of("status", "RESUMED_FROM_CHECKPOINT"));
      Optional<String> readBack = actionExecutor.readCrmSyncedLevel(tenantId, customerCode);
      trace.put("step7_crm_readback", readBack.orElse(""));
      readBack.ifPresent(level -> stateWriter.write(tenantId, stateKey, level));
      taskStore.checkpoint(state, "ACTION_EXECUTED", 7, null, null, null);
    }

    // 步 8：必须先配置回查规则，再执行后置验证；NOT_CONFIGURED 不得算通过。
    // 已认证租户并非恒为 default、状态键也随客户变化：优先取当前租户规则，
    // 无规则时回退 default 租户的模板规则，并按当前客户编码派生状态键。
    // 两层均无规则则保持 NOT_CONFIGURED 拦截（运行时绝不自动登记规则）。
    Optional<PostconditionRule> configured = ruleRegistry.find(tenantId, "ChangeLevel");
    if (configured.isEmpty() && !"default".equals(tenantId)) {
      configured = ruleRegistry.find("default", "ChangeLevel");
    }
    if (configured.isEmpty()) {
      trace.put("step8_verification", "NOT_CONFIGURED");
      return finish(state, "VERIFICATION_NOT_CONFIGURED", 8, trace);
    }
    PostconditionRule template = configured.get();
    PostconditionRule rule = new PostconditionRule(
        template.actionId(), "customer:" + customerCode + ":crm_synced_level",
        template.expectedValue(), template.requirePresent(), template.compensationAction());
    // 把派生规则写回当前租户，确保守卫按同一规则回读（模板租户不变，仍可被未配置检测捕获）。
    if (!tenantId.equals("default")) {
      ruleRegistry.save(tenantId, rule);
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
