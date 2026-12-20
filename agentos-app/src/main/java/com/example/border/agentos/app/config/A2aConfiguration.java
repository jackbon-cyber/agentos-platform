// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\A2aConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.agent.a2a.AgentCardFactory;
import com.example.border.agentos.agent.a2a.AgentCardRegistry;
import com.example.border.agentos.agent.capability.OntologyActionCatalog;
import com.example.border.agentos.agent.capability.OntologySemanticCapability;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * A2A 发现装配。
 *
 * <p>为什么卡片在启动时生成并注册：卡片是智能体能力的投影，
 * 启动时按真实配置生成可以保证它与实际装配一致；
 * 运行时临时拼装则容易与真实能力漂移。
 */
@Configuration
public class A2aConfiguration {

  /**
   * 卡片注册表，启动时注册当前智能体的卡片。
   *
   * @param actionCatalog 动作目录
   * @param agentName 智能体名称
   * @param version 版本号
   * @return 注册表
   */
  @Bean
  public AgentCardRegistry agentCardRegistry(
      OntologyActionCatalog actionCatalog,
      @Value("${agentos.a2a.agent-name:agentos}") String agentName,
      @Value("${agentos.a2a.version:0.1.0}") String version) {
    AgentCardRegistry registry = new AgentCardRegistry();
    registry.register(new AgentCardFactory(agentName, version)
        .create(List.of(OntologySemanticCapability.CAPABILITY_ID), actionCatalog));
    return registry;
  }
}
