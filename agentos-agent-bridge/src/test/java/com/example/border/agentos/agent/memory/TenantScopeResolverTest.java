// d:\myproject\agentos-platform\agentos-agent-bridge\src\test\java\com\example\border\agentos\agent\memory\TenantScopeResolverTest.java
package com.example.border.agentos.agent.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
import io.github.itaudio.agentplatform.spi.memory.MemoryScope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 记忆作用域解析测试。
 *
 * <p>核心性质：租户只来自服务端上下文；无上下文时失败而不是退化。
 */
class TenantScopeResolverTest {

  private static final String OWNER = "user-1";

  @Test
  @DisplayName("有租户上下文：作用域租户正确")
  void resolvesTenantFromContext() {
    TenantContext context = new TenantContext();
    TenantScopeResolver resolver = new TenantScopeResolver(context, OWNER);

    MemoryScope scope = context.callInTenant(
        TenantId.of("tenant-a"), () -> resolver.currentScope());

    assertThat(scope.tenantId()).isEqualTo("tenant-a");
    assertThat(scope.ownerKey()).isEqualTo(OWNER);
  }

  @Test
  @DisplayName("无租户上下文：失败，不退化为默认租户")
  void failsWithoutTenant() {
    TenantScopeResolver resolver = new TenantScopeResolver(new TenantContext(), OWNER);

    assertThatThrownBy(resolver::currentScope)
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("所有者键前后空白被去除")
  void ownerKeyNormalized() {
    TenantContext context = new TenantContext();
    TenantScopeResolver resolver = new TenantScopeResolver(context, "  user-1  ");

    MemoryScope scope = context.callInTenant(
        TenantId.of("tenant-a"), () -> resolver.currentScope());

    assertThat(scope.ownerKey()).isEqualTo("user-1");
  }

  @Test
  @DisplayName("所有者键为空：构造失败")
  void blankOwnerRejected() {
    assertThatThrownBy(() -> new TenantScopeResolver(new TenantContext(), "  "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("owner");
  }

  @Test
  @DisplayName("同一所有者跨租户：作用域不相等")
  void scopesDifferAcrossTenants() {
    TenantContext context = new TenantContext();
    TenantScopeResolver resolver = new TenantScopeResolver(context, OWNER);

    MemoryScope inA = context.callInTenant(
        TenantId.of("tenant-a"), () -> resolver.currentScope());
    MemoryScope inB = context.callInTenant(
        TenantId.of("tenant-b"), () -> resolver.currentScope());

    assertThat(inA).isNotEqualTo(inB);
  }
}
