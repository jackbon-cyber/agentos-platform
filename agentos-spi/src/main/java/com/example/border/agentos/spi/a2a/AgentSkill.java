// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\a2a\AgentSkill.java
package com.example.border.agentos.spi.a2a;

/**
 * 智能体对外暴露的一项技能。
 *
 * <p>为什么带输入模式名：调用方在发起协作前需要知道该传什么参数，
 * 只有描述没有模式等于让调用方猜。
 *
 * @param id 技能标识，卡片内唯一
 * @param description 技能说明
 * @param inputSchema 输入模式名称
 */
public record AgentSkill(String id, String description, String inputSchema) {

  public AgentSkill {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("技能 id 不能为空");
    }
    if (description == null || description.isBlank()) {
      throw new IllegalArgumentException("技能 description 不能为空");
    }
    if (inputSchema == null || inputSchema.isBlank()) {
      throw new IllegalArgumentException("技能 inputSchema 不能为空");
    }
  }
}
