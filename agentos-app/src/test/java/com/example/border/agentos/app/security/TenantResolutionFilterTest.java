// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\security\TenantResolutionFilterTest.java
package com.example.border.agentos.app.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 租户解析测试。
 *
 * <p>为什么必须测「客户端自报的 tenant 被忽略」：
 * 一旦采信请求体或请求头，隔离就退化为客户端说了算，
 * 任何调用方都能读写其他租户的数据。
 */
class TenantResolutionFilterTest {

  private static final String WORKSPACE = "ws-a";
  private static final String TENANT = "tenant-a";

  private SsoService ssoService;
  private TenantRegistry tenantRegistry;
  private TenantContext tenantContext;
  private TenantResolver resolver;

  @BeforeEach
  void setUp() {
    ssoService = new SsoService();
    ssoService.registerIdpAccount("user-1", WORKSPACE, "OPERATOR");

    tenantRegistry = new TenantRegistry();
    tenantRegistry.register(TENANT, "租户 A");
    tenantRegistry.createWorkspace(WORKSPACE, TenantId.of(TENANT));

    tenantContext = new TenantContext();
    resolver = new TenantResolver(ssoService, tenantRegistry, tenantContext);
  }

  @Test
  @DisplayName("有效会话：租户由会话的 Workspace 推导")
  void resolvesTenantFromSession() {
    Session session = ssoService.login("user-1", "token-1");

    TenantId resolved = resolver.resolve(session, Instant.now());

    assertThat(resolved.value()).isEqualTo(TENANT);
  }

  @Test
  @DisplayName("客户端自报的 tenant 被忽略，以会话为准")
  void ignoresClientSuppliedTenant() {
    Session session = ssoService.login("user-1", "token-2");

    // 客户端声称自己是 tenant-b，但会话属于 tenant-a。
    TenantId resolved = resolver.resolve(
        session, Instant.now(), Map.of("tenant_id", "tenant-b", "X-Tenant-Id", "tenant-b"));

    assertThat(resolved.value()).isEqualTo(TENANT);
  }

  @Test
  @DisplayName("已登出的会话被拒绝")
  void rejectsLoggedOutSession() {
    Session session = ssoService.login("user-1", "token-3");
    ssoService.logout("token-3");

    assertThatThrownBy(() -> resolver.resolve(session, Instant.now()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("登出");
  }

  @Test
  @DisplayName("过期会话被拒绝")
  void rejectsExpiredSession() {
    Session session = ssoService.login("user-1", "token-4");

    assertThatThrownBy(() -> resolver.resolve(session, Instant.now().plusSeconds(7200)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("过期");
  }

  @Test
  @DisplayName("未注册的 Workspace 被拒绝，不回落默认租户")
  void rejectsUnknownWorkspace() {
    SsoService otherSso = new SsoService();
    otherSso.registerIdpAccount("user-9", "ws-unknown", "OPERATOR");
    Session session = otherSso.login("user-9", "token-5");
    TenantResolver strictResolver =
        new TenantResolver(otherSso, tenantRegistry, tenantContext);

    assertThatThrownBy(() -> strictResolver.resolve(session, Instant.now()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Workspace");
  }
}
