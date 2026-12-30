// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\FdeConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.app.fde.EvalLabService;
import com.example.border.agentos.app.fde.FdeService;
import com.example.border.agentos.app.fde.IntegrationHubService;
import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 阶段5 FDE 装配：评估实验室复用桥接上下文链，现场与集成服务为进程内租户隔离存储。
 *
 * <p>为什么集中装配：部署实现（进程内 vs JDBC）切换只改此处，避免控制器感知存储介质。
 */
@Configuration
public class FdeConfiguration {

  /** 评估实验室服务（经桥接链真实产出）。 */
  @Bean
  public EvalLabService evalLabService(OntologyContextAdapter ontologyContextAdapter) {
    return new EvalLabService(ontologyContextAdapter);
  }

  /** FDE 现场画像与遥测服务。 */
  @Bean
  public FdeService fdeService() {
    return new FdeService();
  }

  /** 企业集成中心服务。 */
  @Bean
  public IntegrationHubService integrationHubService() {
    return new IntegrationHubService();
  }
}
