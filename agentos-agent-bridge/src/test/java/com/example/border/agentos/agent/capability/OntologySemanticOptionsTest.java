// d:\myproject\agentos-platform\agentos-agent-bridge\src\test\java\com\example\border\agentos\agent\capability\OntologySemanticOptionsTest.java
package com.example.border.agentos.agent.capability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 能力配置测试。
 *
 * <p>为什么在构造时校验：装配阶段才发现的缺配置，会在智能体已经部分构建后才失败，
 * 排查成本远高于在配置对象生成时就拒绝。
 */
class OntologySemanticOptionsTest {

  @Test
  @DisplayName("合法配置可构造，并保留字段")
  void validOptions() {
    OntologySemanticOptions options =
        new OntologySemanticOptions("ws-a", "ontology-v3", List.of("子智能体"), 10, 20);

    assertThat(options.workspaceId()).isEqualTo("ws-a");
    assertThat(options.modelVersion()).isEqualTo("ontology-v3");
    assertThat(options.maxObjects()).isEqualTo(10);
    assertThat(options.maxRules()).isEqualTo(20);
  }

  @Test
  @DisplayName("缺少工作空间：构造即失败，且消息指明字段")
  void blankWorkspaceRejected() {
    assertThatThrownBy(
            () -> new OntologySemanticOptions(" ", "ontology-v3", List.of(), 10, 20))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("workspaceId");
  }

  @Test
  @DisplayName("容量上限为负：构造即失败")
  void negativeLimitRejected() {
    assertThatThrownBy(
            () -> new OntologySemanticOptions("ws-a", "ontology-v3", List.of(), -1, 20))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("maxObjects");
  }
}
