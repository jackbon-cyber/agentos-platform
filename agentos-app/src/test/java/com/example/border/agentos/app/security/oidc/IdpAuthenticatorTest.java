// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\security\oidc\IdpAuthenticatorTest.java
package com.example.border.agentos.app.security.oidc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 认证模式测试：演示模式与 OIDC 模式的边界。
 */
class IdpAuthenticatorTest {

  @Test
  @DisplayName("OIDC 模式下不提供任何演示账号")
  void oidcModeHasNoDemoAccounts() {
    OidcProperties properties =
        new OidcProperties(
            OidcProperties.Mode.OIDC,
            "https://idp.example.com",
            "agentos",
            null,
            Duration.ofSeconds(60),
            Duration.ofMinutes(5),
            "workspace_id",
            "role",
            Map.of(),
            Map.of());
    OidcIdpAuthenticator authenticator =
        new OidcIdpAuthenticator(
            new OidcTokenVerifier(
                properties, (kid, alg) -> {
                  throw new OidcException(OidcException.Reason.JWKS_UNAVAILABLE, "测试无公钥");
                }, java.time.Clock.systemUTC()),
            new ClaimMapper(properties));

    // 关键：生产模式绝不能留一个免校验的后门账号。
    assertThat(authenticator.demoAccounts()).isEmpty();
    assertThat(authenticator.enforcesCredentials()).isTrue();
  }

  @Test
  @DisplayName("OIDC 模式下伪造令牌被拒绝，且不采信请求体里的 userId")
  void oidcModeRejectsForgedToken() {
    OidcProperties properties =
        new OidcProperties(
            OidcProperties.Mode.OIDC,
            "https://idp.example.com",
            "agentos",
            null,
            Duration.ofSeconds(60),
            Duration.ofMinutes(5),
            "workspace_id",
            "role",
            Map.of(),
            Map.of());
    OidcIdpAuthenticator authenticator =
        new OidcIdpAuthenticator(
            new OidcTokenVerifier(
                properties, (kid, alg) -> {
                  throw new OidcException(OidcException.Reason.JWKS_UNAVAILABLE, "测试无公钥");
                }, java.time.Clock.systemUTC()),
            new ClaimMapper(properties));

    // 即使自称是 demo-user，也必须因为令牌无法验证而失败。
    assertThatThrownBy(() -> authenticator.authenticate("demo-user", "not-a-jwt"))
        .isInstanceOf(OidcException.class);
  }

  @Test
  @DisplayName("演示模式显式声明不校验凭据")
  void demoModeAdmitsNoEnforcement() {
    DemoIdpAuthenticator authenticator =
        new DemoIdpAuthenticator(
            Map.of("demo-user", new ClaimMapper.MappedIdentity("demo-user", "ws-a", "OPERATOR")));

    // 关键：模式必须自述其安全性，而不是看起来和生产一样。
    assertThat(authenticator.enforcesCredentials()).isFalse();
    assertThat(authenticator.describe()).contains("不校验");
    assertThat(authenticator.authenticate("demo-user", "anything").workspaceId()).isEqualTo("ws-a");
    assertThatThrownBy(() -> authenticator.authenticate("unknown", "anything"))
        .isInstanceOf(OidcException.class);
  }
}
