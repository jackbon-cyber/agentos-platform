// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\security\oidc\IdentityConvergenceServiceTest.java
package com.example.border.agentos.app.security.oidc;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** IdP 收敛判定测试：演示模式与强校验模式。 */
class IdentityConvergenceServiceTest {

  @Test
  @DisplayName("演示 IdP → DEMO_ONLY 且非 production-ready")
  void demoIsDemoOnly() {
    DemoIdpAuthenticator demo = new DemoIdpAuthenticator(Map.of(
        "demo-user", new ClaimMapper.MappedIdentity("demo-user", "ws-a", "OPERATOR")));
    IdentityConvergenceService service = new IdentityConvergenceService(demo, true);

    IdentityConvergenceService.IdentityStatus status = service.status();
    assertThat(status.verdict()).isEqualTo(IdentityConvergenceService.VERDICT_DEMO_ONLY);
    assertThat(status.enforcesCredentials()).isFalse();
    assertThat(status.demoAccountCount()).isEqualTo(1);
    assertThat(status.productionReady()).isFalse();
  }

  @Test
  @DisplayName("强校验 IdP + 生产模式 → CONVERGED 且 production-ready")
  void enforcingIsConverged() {
    IdpAuthenticator enforcing = new IdpAuthenticator() {
      @Override public ClaimMapper.MappedIdentity authenticate(String userId, String credential) {
        return new ClaimMapper.MappedIdentity("u1", "ws-a", "OPERATOR");
      }
      @Override public boolean enforcesCredentials() { return true; }
      @Override public String describe() { return "OIDC"; }
      @Override public Map<String, ClaimMapper.MappedIdentity> demoAccounts() { return Map.of(); }
    };
    IdentityConvergenceService service = new IdentityConvergenceService(enforcing, true);

    IdentityConvergenceService.IdentityStatus status = service.status();
    assertThat(status.verdict()).isEqualTo(IdentityConvergenceService.VERDICT_CONVERGED);
    assertThat(status.enforcesCredentials()).isTrue();
    assertThat(status.demoAccountCount()).isZero();
    assertThat(status.productionReady()).isTrue();
    assertThat(new IdentityConvergenceService(enforcing, false).status().productionReady()).isFalse();
  }
}
