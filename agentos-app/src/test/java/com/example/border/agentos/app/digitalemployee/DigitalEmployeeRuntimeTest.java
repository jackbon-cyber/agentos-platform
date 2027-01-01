// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\digitalemployee\DigitalEmployeeRuntimeTest.java
package com.example.border.agentos.app.digitalemployee;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.bridge.ontology.action.ActionCompensator;
import com.example.border.agentos.bridge.ontology.action.ActionPostconditionGuard;
import com.example.border.agentos.bridge.ontology.action.BusinessStateReader;
import com.example.border.agentos.bridge.ontology.action.PostconditionRuleRegistry;
import com.example.border.agentos.bridge.wiki.WikiBridgeClient;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.postcondition.CompensationRecord;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** C001 九步四分支单元测试：资格不足、需审批、中断续跑、验证失败与未配置规则。 */
class DigitalEmployeeRuntimeTest {

  private static final String TENANT = "default";
  private static final String TASK_ID = "task-c001";
  private static final String IDEM_KEY = "idem-c001";

  private StubState state;
  private InMemoryDigitalEmployeeTaskStore taskStore;
  private InMemoryRuleRegistry ruleRegistry;
  private DigitalEmployeeRuntime runtime;
  private boolean actionExecuted;
  private String crmSyncedLevel;

  @BeforeEach
  void setUp() {
    state = new StubState();
    taskStore = new InMemoryDigitalEmployeeTaskStore();
    ruleRegistry = new InMemoryRuleRegistry();
    actionExecuted = false;
    WikiBridgeClient wiki = new WikiBridgeClient() {
      @Override
      public List<Map<String, Object>> loadTopicContext(
          String tenantId, String topic, List<String> documents) {
        return List.of(Map.of("id", "vip-eligibility-rules"));
      }

      @Override
      public List<Map<String, Object>> ingestBundle(String tenantId, List<String> documents) {
        return List.of();
      }
    };
    C001ActionExecutor executor = new C001ActionExecutor() {
      @Override
      public Map<String, Object> assessEligibility(String tenantId, Map<String, Object> attributes) {
        return DigitalEmployeeRuntimeTest.this.assess(attributes);
      }

      @Override
      public Map<String, Object> executeChangeLevel(
          String tenantId, String customerCode, String idempotencyKey,
          boolean approvalRequired, boolean approvalGranted) {
        return executeChangeLevel(tenantId, customerCode, idempotencyKey,
            approvalRequired, approvalGranted, false);
      }

      @Override
      public Map<String, Object> executeChangeLevel(
          String tenantId, String customerCode, String idempotencyKey,
          boolean approvalRequired, boolean approvalGranted, boolean simulateCrmDesync) {
        if (actionExecuted) {
          return Map.of("status", "DUPLICATE", "crmSyncedLevel", "VIP");
        }
        actionExecuted = true;
        // 独立 CRM 状态：动作返回值与 CRM 实际写入可不一致（desync 时写错等级）。
        crmSyncedLevel = simulateCrmDesync ? "STANDARD" : "VIP";
        return Map.of("status", "SUCCEEDED", "crmSyncedLevel", crmSyncedLevel);
      }

      @Override
      public Optional<String> readCrmSyncedLevel(String tenantId, String customerCode) {
        return Optional.ofNullable(crmSyncedLevel);
      }
    };
    runtime = new DigitalEmployeeRuntime(wiki, taskStore, state, state, ruleRegistry,
        new ActionPostconditionGuard(ruleRegistry, state, (tenant, action, idem, comp, reason) -> {
          state.compensations++;
          return new CompensationRecord(action, idem, comp,
              CompensationRecord.CompensationOutcome.COMPENSATED, reason, Instant.now());
        }),
        executor);
  }

  @Test
  @DisplayName("分支一：资格不足时不执行动作并归档为 REJECTED_INSUFFICIENT")
  void rejectsInsufficientCustomer() {
    Map<String, Object> result = runtime.execute(TENANT, TASK_ID, "C001", IDEM_KEY,
        Map.of("level", "STANDARD", "annual_order_amount", "50000.00",
            "major_breach_open", false, "strategic_account", false), false, false);
    assertThat(result).containsEntry("status", "REJECTED_INSUFFICIENT");
    assertThat(actionExecuted).isFalse();
  }

  @Test
  @DisplayName("分支二：需审批时暂停在步 5，审批通过后完成九步")
  void pausesForApprovalAndResumes() {
    Map<String, Object> attributes = eligibleAttributes(true);
    Map<String, Object> paused = runtime.execute(TENANT, TASK_ID, "C001", IDEM_KEY,
        attributes, false, false);
    assertThat(paused).containsEntry("step5_approval", "WAITING_APPROVAL");
    assertThat(actionExecuted).isFalse();
    assertThat(taskStore.find(TENANT, TASK_ID).orElseThrow().checkpointStep()).isEqualTo(5);

    Map<String, Object> completed = runtime.execute(TENANT, TASK_ID, "C001", IDEM_KEY,
        attributes, true, false);
    assertThat(completed).containsEntry("status", "COMPLETED");
    assertThat(completed).containsEntry("step8_verification", "VERIFIED");
    assertThat(actionExecuted).isTrue();
    assertThat(state.values).containsEntry("customer:C001:crm_synced_level", "VIP");
  }

  @Test
  @DisplayName("分支三：步 7 中断后按检查点与幂等键续跑，动作只执行一次")
  void resumesFromCheckpointWithoutDuplicateAction() {
    Map<String, Object> attributes = eligibleAttributes(false);
    // 模拟中断前动作已执行且 CRM 已同步：续跑只独立回读、不再执行动作。
    crmSyncedLevel = "VIP";
    var stateBefore = taskStore.create(TENANT, TASK_ID, "C001", IDEM_KEY);
    taskStore.checkpoint(stateBefore, "ACTION_EXECUTED", 7, null, null, null);
    Map<String, Object> resumed = runtime.execute(TENANT, TASK_ID, "C001", IDEM_KEY,
        attributes, false, false);
    assertThat(resumed).containsEntry("resumed", true).containsEntry("status", "COMPLETED");
    assertThat(actionExecuted).isFalse();
    assertThat(state.values).containsEntry("customer:C001:crm_synced_level", "VIP");
  }

  @Test
  @DisplayName("分支四：回读不匹配触发 MISMATCH、补偿与 VERIFICATION_FAILED")
  void recordsCompensationOnVerificationFailure() {
    Map<String, Object> result = runtime.execute(TENANT, TASK_ID, "C001", IDEM_KEY,
        eligibleAttributes(false), false, true);
    assertThat(result).containsEntry("step8_verification", "MISMATCH")
        .containsEntry("status", "VERIFICATION_FAILED");
    assertThat(state.compensations).isEqualTo(1);
  }

  @Test
  @DisplayName("未配置回查规则时禁止标记 COMPLETED")
  void blocksCompletionWhenRuleNotConfigured() {
    ruleRegistry.rules.clear();
    Map<String, Object> result = runtime.execute(TENANT, TASK_ID, "C001", IDEM_KEY,
        eligibleAttributes(false), false, false);
    assertThat(result).containsEntry("step8_verification", "NOT_CONFIGURED")
        .containsEntry("status", "VERIFICATION_NOT_CONFIGURED");
  }

  private static Map<String, Object> eligibleAttributes(boolean strategic) {
    return Map.of("level", "SILVER", "annual_order_amount", "120000.00",
        "major_breach_open", false, "strategic_account", strategic);
  }

  private static Map<String, Object> assess(Map<String, Object> attributes) {
    var amount = new java.math.BigDecimal(String.valueOf(attributes.get("annual_order_amount")));
    boolean eligible = amount.compareTo(new java.math.BigDecimal("100000.00")) >= 0
        && !Boolean.TRUE.equals(attributes.get("major_breach_open"));
    boolean approval = Boolean.TRUE.equals(attributes.get("strategic_account"))
        || amount.compareTo(new java.math.BigDecimal("500000.00")) > 0;
    return Map.of("eligible", eligible, "approvalRequired", approval);
  }

  private static final class StubState implements BusinessStateReader, BusinessStateWriter {
    private final Map<String, String> values = new LinkedHashMap<>(16);
    private int compensations;

    @Override
    public Optional<String> read(String tenantId, String stateKey) {
      return Optional.ofNullable(values.get(stateKey));
    }

    @Override
    public void write(String tenantId, String stateKey, String stateValue) {
      values.put(stateKey, stateValue);
    }
  }

  private static final class InMemoryRuleRegistry implements PostconditionRuleRegistry {
    private final Map<String, PostconditionRule> rules = new LinkedHashMap<>(16);

    InMemoryRuleRegistry() {
      rules.put("ChangeLevel", new PostconditionRule(
          "ChangeLevel", "customer:C001:crm_synced_level", "VIP", true, "RevertChangeLevel"));
    }

    @Override
    public Optional<PostconditionRule> find(String tenantId, String actionId) {
      return Optional.ofNullable(rules.get(actionId));
    }

    @Override
    public List<PostconditionRule> list(String tenantId) {
      return List.copyOf(rules.values());
    }

    @Override
    public void save(String tenantId, PostconditionRule rule) {
      rules.put(rule.actionId(), rule);
    }

    @Override
    public int delete(String tenantId, String actionId) {
      return rules.remove(actionId) == null ? 0 : 1;
    }
  }
}
