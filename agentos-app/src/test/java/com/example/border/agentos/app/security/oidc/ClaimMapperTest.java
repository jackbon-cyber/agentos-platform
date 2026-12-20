// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\security\oidc\ClaimMapperTest.java
package com.example.border.agentos.app.security.oidc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 声明映射测试。
 *
 * <p>为什么重点测「缺失时拒绝」：映射的默认值一旦是放行，
 * 一个缺少 workspace 声明的令牌就会落到某个共享租户上。
 */
class ClaimMapperTest {

  private OidcProperties properties(Map<String, String> groupToWorkspace) {
    return new OidcProperties(
        OidcProperties.Mode.OIDC,
        "https://idp.example.com",
        "agentos",
        null,
        Duration.ofSeconds(60),
        Duration.ofMinutes(5),
        "workspace_id",
        "role",
        groupToWorkspace,
        Map.of("agentos-admin", "ADMIN"));
  }

  private Map<String, Object> claims() {
    Map<String, Object> claims = new LinkedHashMap<>();
    claims.put("sub", "user-1");
    claims.put("workspace_id", "ws-a");
    claims.put("role", "OPERATOR");
    return claims;
  }

  @Test
  @DisplayName("从声明的 sub / workspace / role 映射身份")
  void mapsFromClaims() {
    ClaimMapper.MappedIdentity identity =
        new ClaimMapper(properties(Map.of())).map(claims());

    assertThat(identity.userId()).isEqualTo("user-1");
    assertThat(identity.workspaceId()).isEqualTo("ws-a");
    assertThat(identity.role()).isEqualTo("OPERATOR");
  }

  @Test
  @DisplayName("缺少 Workspace 声明时必须拒绝，而不是给一个默认租户")
  void missingWorkspaceRejected() {
    Map<String, Object> claims = claims();
    claims.remove("workspace_id");

    assertThatThrownBy(() -> new ClaimMapper(properties(Map.of())).map(claims))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.MISSING_CLAIM);
  }

  @Test
  @DisplayName("组映射可作为 Workspace 与角色的来源")
  void mapsFromGroups() {
    Map<String, Object> claims = claims();
    claims.remove("workspace_id");
    claims.remove("role");
    claims.put("groups", List.of("agentos-admin"));

    ClaimMapper.MappedIdentity identity =
        new ClaimMapper(properties(Map.of("agentos-admin", "ws-admin"))).map(claims);

    assertThat(identity.workspaceId()).isEqualTo("ws-admin");
    assertThat(identity.role()).isEqualTo("ADMIN");
  }

  @Test
  @DisplayName("缺少角色时降级为只读，而不是继承更高权限")
  void missingRoleDefaultsToViewer() {
    Map<String, Object> claims = claims();
    claims.remove("role");

    assertThat(new ClaimMapper(properties(Map.of())).map(claims).role()).isEqualTo("VIEWER");
  }
}
