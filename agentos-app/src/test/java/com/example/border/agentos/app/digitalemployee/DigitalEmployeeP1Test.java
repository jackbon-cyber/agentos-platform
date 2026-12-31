// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\digitalemployee\DigitalEmployeeP1Test.java
package com.example.border.agentos.app.digitalemployee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.app.security.oidc.ClaimMapper;
import com.example.border.agentos.app.security.oidc.DemoIdpAuthenticator;
import com.example.border.agentos.app.security.oidc.IdpAuthenticator;
import io.github.itaudio.agentplatform.spi.planning.Planner;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** P1 单元测试：语义规划、岗位包完整性与自主门禁、统一鉴权判定。 */
class DigitalEmployeeP1Test {

  private static Planner.PlanRequest request(String goal) {
    return new Planner.PlanRequest("tenant-a", "session-1", "instruction-1", goal, List.of());
  }

  @Test
  @DisplayName("语义规划：VIP 目标生成有序四步，未知目标回退模板单步")
  void semanticPlannerMapsVipGoalAndFallsBack() {
    SemanticPlanner planner = new SemanticPlanner();
    assertThat(planner.plan(request("将客户 C001 升级为 VIP")).stepIds())
        .containsExactly("checkApproval", "ChangeLevel", "crmSync", "readback");
    assertThat(planner.plan(request("整理一份会议纪要")).steps()).hasSize(1);
    assertThatThrownBy(() -> planner.plan(null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("岗位包：预置包五清单与 KPI 完整，空 KPI 被拒绝")
  void rolePackPresetsCompleteAndRejectEmptyKpi() {
    RolePackCatalog catalog = new RolePackCatalog();
    DigitalEmployeeRolePack pack = catalog.find(RolePackCatalog.CUSTOMER_VIP_OPERATOR).orElseThrow();
    assertThat(pack.responsibilities()).isNotEmpty();
    assertThat(pack.knowledgeTopics()).contains("vip-upgrade");
    assertThat(pack.skills()).isNotEmpty();
    assertThat(pack.permittedActions()).contains("ChangeLevel");
    assertThat(pack.workflowSteps()).isNotEmpty();
    assertThat(pack.kpiTargets()).isNotEmpty();
    assertThat(pack.autonomyLevel()).isEqualTo(AutonomyLevel.L2_SEMI_AUTONOMOUS);
    assertThatThrownBy(() -> new DigitalEmployeeRolePack(
        "broken", "坏包", List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
        AutonomyLevel.L1_ASSISTED, List.of()))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("KPI");
    assertThatThrownBy(() -> new KpiTarget("", "percent", BigDecimal.ONE))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("自主等级：L1 恒需审批、L3 恒免审批、L2 跟随资格判定")
  void autonomyLevelsGateApproval() {
    assertThat(AutonomyLevel.L1_ASSISTED.requiresApproval(false)).isTrue();
    assertThat(AutonomyLevel.L3_AUTONOMOUS.requiresApproval(true)).isFalse();
    assertThat(AutonomyLevel.L2_SEMI_AUTONOMOUS.requiresApproval(true)).isTrue();
    assertThat(AutonomyLevel.L2_SEMI_AUTONOMOUS.requiresApproval(false)).isFalse();
  }

  @Test
  @DisplayName("岗位包授权检查：权限内放行、权限外拒绝")
  void rolePackCheckerAuthorizesOnlyPermittedActions() {
    DigitalEmployeeRolePack pack = new RolePackCatalog().find(RolePackCatalog.CUSTOMER_VIP_OPERATOR).orElseThrow();
    RolePackAuthorizationChecker checker = new RolePackAuthorizationChecker(pack);
    assertThat(checker.authorized("tenant-a", "ChangeLevel")).isTrue();
    assertThat(checker.authorized("tenant-a", "DeleteCustomer")).isFalse();
    assertThat(checker.authorized("", "ChangeLevel")).isFalse();
  }

  private static UnifiedAuthService authService(boolean productionMode, boolean enforcing) {
    IdpAuthenticator idp = enforcing
        ? new StubIdp(true)
        : new DemoIdpAuthenticator(Map.of(
            "demo-user", new ClaimMapper.MappedIdentity("demo-user", "ws-a", "OPERATOR")));
    var pack = new RolePackCatalog().find(RolePackCatalog.CUSTOMER_VIP_OPERATOR).orElseThrow();
    return new UnifiedAuthService(idp, List.of(new RolePackAuthorizationChecker(pack)), productionMode);
  }

  @Test
  @DisplayName("统一鉴权：已认证且授权放行；未知动作与未知轨拒绝")
  void unifiedAuthAllowsAuthorisedAndFailsClosed() {
    UnifiedAuthService service = authService(false, false);
    var allowed = service.decideUser("tenant-a", "demo-user", "ignored", "ChangeLevel");
    assertThat(allowed.allowed()).isTrue();
    assertThat(allowed.reason()).isEqualTo("ALLOWED");
    assertThat(allowed.workspaceId()).isEqualTo("ws-a");

    assertThat(service.decideUser("tenant-a", "demo-user", "ignored", "DeleteCustomer").reason())
        .isEqualTo("ACTION_NOT_AUTHORISED");
    assertThat(service.decide("BASIC", "tenant-a", "demo-user", "x", "ChangeLevel").reason())
        .isEqualTo("UNKNOWN_AUTH_TRACK");
    assertThat(service.decideUser("tenant-a", "ghost", "x", "ChangeLevel").reason())
        .isEqualTo("AUTHENTICATION_FAILED");
    assertThat(service.decideService("tenant-a", "agentos-runtime", "ChangeLevel").allowed()).isTrue();
    assertThat(service.decideService("tenant-a", " ", "ChangeLevel").allowed()).isFalse();
  }

  @Test
  @DisplayName("统一鉴权：生产模式拒绝演示 IdP")
  void unifiedAuthRejectsDemoIdpInProduction() {
    UnifiedAuthService service = authService(true, false);
    assertThat(service.decideUser("tenant-a", "demo-user", "ignored", "ChangeLevel").reason())
        .isEqualTo("DEMO_IDP_NOT_ALLOWED_IN_PRODUCTION");
    UnifiedAuthService prod = authService(true, true);
    assertThat(prod.decideUser("tenant-a", "alice", "token", "ChangeLevel").allowed()).isTrue();
  }

  /** 测试用强校验 IdP 桩：仅接受固定令牌。 */
  private static final class StubIdp implements IdpAuthenticator {
    private final boolean enforcing;
    StubIdp(boolean enforcing) { this.enforcing = enforcing; }
    @Override public ClaimMapper.MappedIdentity authenticate(String submittedUserId, String credential) {
      if (!"token".equals(credential)) {
        throw new IllegalArgumentException("bad credential");
      }
      return new ClaimMapper.MappedIdentity(submittedUserId, "ws-prod", "OPERATOR");
    }
    @Override public boolean enforcesCredentials() { return enforcing; }
    @Override public String describe() { return "stub"; }
    @Override public Map<String, ClaimMapper.MappedIdentity> demoAccounts() { return Map.of(); }
  }
}
