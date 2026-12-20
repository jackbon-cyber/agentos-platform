// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\a2a\AgentCard.java
package com.example.border.agentos.spi.a2a;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 智能体自描述卡片，是 A2A 协作的发现入口。
 *
 * <p>为什么在构造时就校验：卡片是跨进程交换的元数据，
 * 非法卡片一旦生成，错误只会在调用方解析时才暴露。
 *
 * <p>为什么列表做不可变副本：卡片会在多线程间共享，
 * 可变列表会导致「查到一半内容变了」这类难以复现的问题。
 *
 * @param name 智能体名称，全局唯一
 * @param description 智能体说明
 * @param version 版本号
 * @param capabilities 能力列表
 * @param skills 技能列表
 */
public record AgentCard(
    String name,
    String description,
    String version,
    List<AgentCapabilityDescriptor> capabilities,
    List<AgentSkill> skills) {

  public AgentCard {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("name 不能为空");
    }
    if (description == null || description.isBlank()) {
      throw new IllegalArgumentException("description 不能为空");
    }
    if (version == null || version.isBlank()) {
      throw new IllegalArgumentException("version 不能为空");
    }
    capabilities = capabilities == null ? List.of() : List.copyOf(capabilities);
    skills = skills == null ? List.of() : List.copyOf(skills);

    // 重复技能标识会让调用方无法确定该调哪个实现。
    Set<String> seenSkillIds = new HashSet<>(16);
    for (AgentSkill skill : skills) {
      if (!seenSkillIds.add(skill.id())) {
        throw new IllegalArgumentException("技能标识重复: " + skill.id());
      }
    }
  }
}
