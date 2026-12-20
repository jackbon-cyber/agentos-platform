// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\MemoryTenantIsolationTest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
import io.github.itaudio.agentplatform.spi.memory.MemoryScope;
import io.github.itaudio.agentplatform.spi.memory.ScopeResolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 记忆作用域的租户隔离端到端测试。
 *
 * <p>为什么在完整上下文中验证：作用域来自请求级租户上下文，
 * 只测解析器无法证明它与真实装配的 TenantContext 是同一个实例。
 */
@SpringBootTest(properties = "agentos.memory.enabled=true")
class MemoryTenantIsolationTest {

  @Autowired
  private ScopeResolver scopeResolver;

  @Autowired
  private TenantContext tenantContext;

  @Test
  @DisplayName("同一所有者跨租户：作用域不相等，记忆不串用")
  void sameOwnerDifferentTenantsAreIsolated() {
    MemoryScope inA = tenantContext.callInTenant(
        TenantId.of("tenant-a"), scopeResolver::currentScope);
    MemoryScope inB = tenantContext.callInTenant(
        TenantId.of("tenant-b"), scopeResolver::currentScope);

    assertThat(inA.ownerKey()).isEqualTo(inB.ownerKey());
    assertThat(inA).isNotEqualTo(inB);
  }

  @Test
  @DisplayName("租户上下文结束后：不残留上一个租户")
  void noTenantLeakAfterScope() {
    tenantContext.runInTenant(TenantId.of("tenant-a"), () -> { });

    assertThat(tenantContext.current()).isEmpty();
  }
}
