// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\config\MemoryCapabilityConfigurationTest.java
package com.example.border.agentos.app.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.itaudio.agentplatform.spi.capability.AgentCapability;
import io.github.itaudio.agentplatform.spi.memory.ScopeResolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * 记忆装配测试。
 *
 * <p>为什么分两组：默认关闭与显式启用是两条不同的装配路径，
 * 只测其中一条会漏掉「关闭时其实还有 Bean」这类问题。
 */
class MemoryCapabilityConfigurationTest {

  @Nested
  @SpringBootTest(properties = "agentos.memory.enabled=false")
  class WhenDisabled {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("默认关闭：不存在任何记忆能力 Bean")
    void noMemoryBeans() {
      assertThat(context.getBeanNamesForType(ScopeResolver.class)).isEmpty();
    }
  }

  @Nested
  @SpringBootTest(properties = "agentos.memory.enabled=true")
  class WhenEnabled {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("启用：四类能力与作用域解析器齐全")
    void allMemoryBeansPresent() {
      assertThat(context.getBeansOfType(AgentCapability.class).keySet())
          .contains("shortTermMemoryCapability", "workingMemoryCapability",
              "episodicMemoryCapability", "longTermMemoryCapability");
      assertThat(context.getBeanNamesForType(ScopeResolver.class)).hasSize(1);
    }

    @Test
    @DisplayName("启用：解析器在有租户上下文时返回该租户")
    void resolverUsesTenantContext() {
      ScopeResolver resolver = context.getBean(ScopeResolver.class);
      com.example.border.platform.model.TenantContext tenantContext =
          context.getBean(com.example.border.platform.model.TenantContext.class);

      assertThat(tenantContext.callInTenant(
              com.example.border.platform.model.TenantId.of("tenant-a"),
              resolver::currentScope)
          .tenantId()).isEqualTo("tenant-a");
    }
  }
}
