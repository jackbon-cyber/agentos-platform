// d:\myproject\agentos-platform\agentos-agent-bridge\src\test\java\com\example\border\agentos\agent\a2a\AgentCardFactoryTest.java
package com.example.border.agentos.agent.a2a;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.spi.a2a.AgentCard;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 卡片工厂测试。
 *
 * <p>为什么工厂必须从真实来源生成而不是手写：手写的卡片会与智能体实际能力漂移，
 * 调用方据此发起协作就会失败。
 */
class AgentCardFactoryTest {

  @Test
  @DisplayName("技能来自动作目录")
  void skillsComeFromActionCatalog() {
    AgentCardFactory factory = new AgentCardFactory("reviewer", "1.0.0");
    AgentCard card = factory.create(
        List.of("rag.ontology"),
        workspaceId -> List.of("ChangeLevel", "ArchiveTask"));

    assertThat(card.name()).isEqualTo("reviewer");
    assertThat(card.version()).isEqualTo("1.0.0");
    assertThat(card.skills()).extracting("id")
        .containsExactly("ChangeLevel", "ArchiveTask");
    assertThat(card.capabilities()).extracting("id").containsExactly("rag.ontology");
  }

  @Test
  @DisplayName("空动作目录生成空技能列表")
  void emptyCatalogYieldsNoSkills() {
    AgentCard card = new AgentCardFactory("reviewer", "1.0.0")
        .create(List.of(), workspaceId -> List.of());

    assertThat(card.skills()).isEmpty();
    assertThat(card.capabilities()).isEmpty();
  }

  @Test
  @DisplayName("能力标识去重并保持顺序")
  void capabilitiesAreDeduplicated() {
    AgentCard card = new AgentCardFactory("reviewer", "1.0.0")
        .create(List.of("b", "a", "b"), workspaceId -> List.of());

    assertThat(card.capabilities()).extracting("id").containsExactly("b", "a");
  }

  @Test
  @DisplayName("动作目录中的空值与重复项被过滤")
  void catalogEntriesSanitized() {
    AgentCard card = new AgentCardFactory("reviewer", "1.0.0")
        .create(List.of(), workspaceId -> java.util.Arrays.asList("A", " ", "A", null));

    assertThat(card.skills()).extracting("id").containsExactly("A");
  }
}
