// d:\myproject\agentos-platform\agentos-agent-bridge\src\test\java\com\example\border\agentos\agent\a2a\AgentCardRegistryTest.java
package com.example.border.agentos.agent.a2a;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.spi.a2a.AgentCard;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 注册表与发现测试。
 *
 * <p>为什么「不存在」必须返回空而不是抛异常：查找是常规路径，
 * 抛异常会迫使每个调用方写 try-catch，最终被吞掉。
 */
class AgentCardRegistryTest {

  private static AgentCard card(String name, String version) {
    return new AgentCard(name, "描述", version, List.of(), List.of());
  }

  @Test
  @DisplayName("注册后可按名称查找")
  void findsRegisteredCard() {
    AgentCardRegistry registry = new AgentCardRegistry();
    registry.register(card("reviewer", "1.0.0"));

    assertThat(registry.find("reviewer")).get()
        .extracting(AgentCard::version).isEqualTo("1.0.0");
  }

  @Test
  @DisplayName("未注册返回空，不抛异常")
  void missingReturnsEmpty() {
    AgentCardRegistry registry = new AgentCardRegistry();

    assertThat(registry.find("missing")).isEmpty();
  }

  @Test
  @DisplayName("同名重复注册：后者覆盖前者，只保留一份")
  void duplicateRegistrationOverwrites() {
    AgentCardRegistry registry = new AgentCardRegistry();
    registry.register(card("reviewer", "1.0.0"));
    registry.register(card("reviewer", "2.0.0"));

    assertThat(registry.listAll()).hasSize(1);
    assertThat(registry.find("reviewer")).get()
        .extracting(AgentCard::version).isEqualTo("2.0.0");
  }

  @Test
  @DisplayName("列出的卡片不可变")
  void listingIsImmutable() {
    AgentCardRegistry registry = new AgentCardRegistry();
    registry.register(card("reviewer", "1.0.0"));

    assertThatThrownBy(() -> registry.listAll().add(card("other", "1.0.0")))
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
