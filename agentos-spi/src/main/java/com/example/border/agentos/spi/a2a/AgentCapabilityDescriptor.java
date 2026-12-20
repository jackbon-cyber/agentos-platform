// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\a2a\AgentCapabilityDescriptor.java
package com.example.border.agentos.spi.a2a;

/**
 * 智能体具备的一项能力。
 *
 * <p>为什么与 {@link AgentSkill} 分开：能力是「能做什么」，
 * 技能是「以什么接口做」。一个能力可能对应多个技能，
 * 合并会导致卡片无法表达这种关系。
 *
 * @param id 能力标识
 * @param description 能力说明
 */
public record AgentCapabilityDescriptor(String id, String description) {

  public AgentCapabilityDescriptor {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("能力 id 不能为空");
    }
    if (description == null || description.isBlank()) {
      throw new IllegalArgumentException("能力 description 不能为空");
    }
  }
}
