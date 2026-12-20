// d:\myproject\agentos-platform\agentos-agent-bridge\src\main\java\com\example\border\agentos\agent\a2a\AgentCardFactory.java
package com.example.border.agentos.agent.a2a;

import com.example.border.agentos.agent.capability.OntologyActionCatalog;
import com.example.border.agentos.spi.a2a.AgentCapabilityDescriptor;
import com.example.border.agentos.spi.a2a.AgentCard;
import com.example.border.agentos.spi.a2a.AgentSkill;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 由真实来源生成 Agent Card。
 *
 * <p>为什么不手写卡片：手写的卡片会与智能体实际能力漂移，
 * 调用方据此发起协作就会失败。技能来自动作目录，能力来自已装配的能力标识。
 */
public final class AgentCardFactory {

  /** 技能的输入模式名称：本体动作统一接收参数映射。 */
  private static final String DEFAULT_INPUT_SCHEMA = "OntologyActionParameters";

  private final String agentName;
  private final String version;

  /**
   * 构造工厂。
   *
   * @param agentName 智能体名称
   * @param version 版本号
   */
  public AgentCardFactory(String agentName, String version) {
    if (agentName == null || agentName.isBlank()) {
      throw new IllegalArgumentException("智能体名称不能为空");
    }
    if (version == null || version.isBlank()) {
      throw new IllegalArgumentException("版本号不能为空");
    }
    this.agentName = agentName;
    this.version = version;
  }

  /**
   * 生成卡片。
   *
   * @param capabilityIds 已装配的能力标识
   * @param actionCatalog 可执行动作目录
   * @return 卡片
   */
  public AgentCard create(List<String> capabilityIds, OntologyActionCatalog actionCatalog) {
    return new AgentCard(
        agentName,
        "由本体语义能力装配的智能体",
        version,
        descriptors(deduplicate(capabilityIds)),
        skills(deduplicate(actionCatalog.executableActions("ws-a"))));
  }

  /** 去重并过滤空值，保持声明顺序。 */
  private static Set<String> deduplicate(List<String> values) {
    Set<String> unique = new LinkedHashSet<>();
    if (values == null) {
      return unique;
    }
    for (String value : values) {
      if (value != null && !value.isBlank()) {
        unique.add(value.trim());
      }
    }
    return unique;
  }

  private static List<AgentCapabilityDescriptor> descriptors(Set<String> ids) {
    return ids.stream()
        .map(id -> new AgentCapabilityDescriptor(id, "能力: " + id))
        .toList();
  }

  private static List<AgentSkill> skills(Set<String> actionIds) {
    return actionIds.stream()
        .map(id -> new AgentSkill(id, "本体动作: " + id, DEFAULT_INPUT_SCHEMA))
        .toList();
  }
}
