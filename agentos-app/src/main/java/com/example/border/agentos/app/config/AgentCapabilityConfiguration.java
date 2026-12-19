// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\AgentCapabilityConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.agent.capability.OntologyActionCatalog;
import com.example.border.agentos.agent.capability.OntologySemanticCapability;
import com.example.border.agentos.agent.capability.OntologySemanticOptions;
import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import io.github.itaudio.agentplatform.spi.capability.AgentCapability;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 智能体能力装配。
 *
 * <p>为什么单独一个配置类：能力是否被注册决定智能体能否拿到本体语义，
 * 这是架构决策，必须一眼可见，而不是散落在某个业务类里。
 */
@Configuration
public class AgentCapabilityConfiguration {

  /**
   * 本体语义能力。
   *
   * <p>以 {@link AgentCapability} 类型暴露：上游装配器按接口收集能力，
   * 具体类型只在需要配置时才被引用。
   *
   * @param contextAdapter 上下文适配器
   * @param actionCatalog 可执行动作目录
   * @param workspaceId 工作空间
   * @param modelVersion 模型版本
   * @param subAgentNames 子智能体名称
   * @param maxObjects 提示中最大对象数
   * @param maxRules 提示中最大规则数
   * @return 能力
   */
  @Bean
  public AgentCapability ontologySemanticCapability(
      OntologyContextAdapter contextAdapter,
      OntologyActionCatalog actionCatalog,
      @Value("${agentos.ontology.workspace-id:ws-a}") String workspaceId,
      @Value("${agentos.ontology.model-version:ontology-v3}") String modelVersion,
      @Value("${agentos.ontology.sub-agent-names:}") List<String> subAgentNames,
      @Value("${agentos.ontology.max-objects:20}") int maxObjects,
      @Value("${agentos.ontology.max-rules:20}") int maxRules) {
    return new OntologySemanticCapability(
        contextAdapter,
        actionCatalog,
        new OntologySemanticOptions(
            workspaceId, modelVersion, subAgentNames, maxObjects, maxRules));
  }

  /**
   * 可执行动作目录。
   *
   * <p>为什么由配置驱动：动作清单属于部署环境的本体模型，
   * 代码里写死会让新增动作必须重新发布。默认空列表：
   * 没有配置就不注册任何工具，避免凭空暴露不存在的动作。
   *
   * @param actions 配置的动作标识
   * @return 目录
   */
  @Bean
  public OntologyActionCatalog ontologyActionCatalog(
      @Value("${agentos.ontology.executable-actions:}") List<String> actions) {
    List<String> configured = actions.stream()
        .filter(action -> action != null && !action.isBlank())
        .map(String::trim)
        .toList();
    return workspaceId -> configured;
  }
}
