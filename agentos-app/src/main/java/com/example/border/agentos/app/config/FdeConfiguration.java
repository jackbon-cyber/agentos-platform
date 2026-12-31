// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\FdeConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.app.fde.EvalLabService;
import com.example.border.agentos.app.fde.EvalRunStore;
import com.example.border.agentos.app.fde.EvaluationDashboardService;
import com.example.border.agentos.app.fde.FdeService;
import com.example.border.agentos.app.fde.InMemoryEvalRunStore;
import com.example.border.agentos.app.fde.IntegrationHubService;
import com.example.border.agentos.app.persistence.JdbcEvalRunStore;
import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.release.ReleaseRepository;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 阶段5 FDE 装配：评估实验室复用桥接上下文链，现场与集成服务为进程内租户隔离存储。
 *
 * <p>为什么集中装配：部署实现（进程内 vs JDBC）切换只改此处，避免控制器感知存储介质。
 */
@Configuration
public class FdeConfiguration {

  /** 配置键：评估运行存储实现（jdbc 默认 / memory 仅测试）。 */
  public static final String EVAL_STORE_PROPERTY = "agentos.evallab.store";

  /** 评估运行 JDBC 存储（默认，重启不丢）。 */
  @Bean
  @ConditionalOnProperty(name = EVAL_STORE_PROPERTY, havingValue = "jdbc", matchIfMissing = true)
  public EvalRunStore jdbcEvalRunStore(DataSource dataSource) {
    return new JdbcEvalRunStore(dataSource);
  }

  /** 评估运行内存存储，仅供单元测试与本地演示。 */
  @Bean
  @ConditionalOnProperty(name = EVAL_STORE_PROPERTY, havingValue = "memory")
  public EvalRunStore inMemoryEvalRunStore() {
    return new InMemoryEvalRunStore();
  }

  /** 评估实验室服务（经桥接链真实产出）。 */
  @Bean
  public EvalLabService evalLabService(
      OntologyContextAdapter ontologyContextAdapter, EvalRunStore store) {
    return new EvalLabService(ontologyContextAdapter, store);
  }

  /** 统一评估看板读模型。 */
  @Bean
  public EvaluationDashboardService evaluationDashboardService(
      EvalLabService evalLabService, FdeService fdeService, ReleaseRepository releaseRepository) {
    return new EvaluationDashboardService(evalLabService, fdeService, releaseRepository);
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
