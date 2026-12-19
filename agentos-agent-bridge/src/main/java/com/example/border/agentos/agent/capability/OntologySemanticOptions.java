// d:\myproject\agentos-platform\agentos-agent-bridge\src\main\java\com\example\border\agentos\agent\capability\OntologySemanticOptions.java
package com.example.border.agentos.agent.capability;

import java.util.List;

/**
 * 本体语义能力的配置。
 *
 * <p>为什么在构造时就校验：装配阶段才暴露的缺配置，会导致智能体已经部分构建后才失败，
 * 排查成本远高于在配置对象生成时拒绝。
 *
 * @param workspaceId 工作空间，必填
 * @param modelVersion 本体模型版本
 * @param subAgentNames 需要装配的子智能体名称
 * @param maxObjects 提示中最多包含的对象数，用于防止提示膨胀
 * @param maxRules 提示中最多包含的规则数
 */
public record OntologySemanticOptions(
    String workspaceId,
    String modelVersion,
    List<String> subAgentNames,
    int maxObjects,
    int maxRules) {

  public OntologySemanticOptions {
    if (workspaceId == null || workspaceId.isBlank()) {
      throw new IllegalArgumentException("workspaceId 不能为空");
    }
    if (modelVersion == null || modelVersion.isBlank()) {
      throw new IllegalArgumentException("modelVersion 不能为空");
    }
    if (maxObjects < 0) {
      throw new IllegalArgumentException("maxObjects 不能为负");
    }
    if (maxRules < 0) {
      throw new IllegalArgumentException("maxRules 不能为负");
    }
    subAgentNames = subAgentNames == null ? List.of() : List.copyOf(subAgentNames);
  }
}
