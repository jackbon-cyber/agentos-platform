// d:\myproject\agentos-platform\agentos-spi\src\test\java\com\example\border\agentos\spi\a2a\AgentCardTest.java
package com.example.border.agentos.spi.a2a;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Agent Card 契约测试。
 *
 * <p>为什么校验放在构造器：卡片是跨进程交换的元数据，
 * 非法卡片一旦生成，错误只会在调用方解析时才暴露，定位成本高得多。
 */
class AgentCardTest {

  private static AgentSkill skill(String id) {
    return new AgentSkill(id, "描述", "InputSchema");
  }

  @Test
  @DisplayName("合法卡片：字段原样保留")
  void validCard() {
    AgentCard card = new AgentCard(
        "reviewer",
        "代码审查智能体",
        "1.0.0",
        List.of(new AgentCapabilityDescriptor("review", "审查能力")),
        List.of(skill("review-diff")));

    assertThat(card.name()).isEqualTo("reviewer");
    assertThat(card.version()).isEqualTo("1.0.0");
    assertThat(card.skills()).hasSize(1);
  }

  @Test
  @DisplayName("名称为空：拒绝并指明字段")
  void blankNameRejected() {
    assertThatThrownBy(() -> new AgentCard(" ", "描述", "1.0.0", List.of(), List.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("name");
  }

  @Test
  @DisplayName("版本为空：拒绝并指明字段")
  void blankVersionRejected() {
    assertThatThrownBy(() -> new AgentCard("reviewer", "描述", "", List.of(), List.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("version");
  }

  @Test
  @DisplayName("技能标识重复：拒绝并指明重复项")
  void duplicateSkillRejected() {
    assertThatThrownBy(
            () -> new AgentCard(
                "reviewer", "描述", "1.0.0", List.of(),
                List.of(skill("dup"), skill("dup"))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("dup");
  }

  @Test
  @DisplayName("技能标识为空：拒绝")
  void blankSkillIdRejected() {
    assertThatThrownBy(() -> new AgentSkill(" ", "描述", "InputSchema"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("id");
  }

  @Test
  @DisplayName("列表不可变：修改入参不影响卡片")
  void listsAreImmutable() {
    List<AgentSkill> mutable = new ArrayList<>();
    mutable.add(skill("s1"));
    AgentCard card = new AgentCard("reviewer", "描述", "1.0.0", List.of(), mutable);

    mutable.add(skill("s2"));

    assertThat(card.skills()).hasSize(1);
    assertThatThrownBy(() -> card.skills().add(skill("s3")))
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
