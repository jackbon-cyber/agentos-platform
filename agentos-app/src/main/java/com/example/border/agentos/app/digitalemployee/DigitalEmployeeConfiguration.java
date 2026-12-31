// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\DigitalEmployeeConfiguration.java
package com.example.border.agentos.app.digitalemployee;

import com.example.border.agentos.bridge.ontology.action.ActionCompensator;
import com.example.border.agentos.bridge.ontology.action.ActionPostconditionGuard;
import com.example.border.agentos.bridge.ontology.action.BusinessStateReader;
import com.example.border.agentos.bridge.ontology.action.PostconditionRuleRegistry;
import com.example.border.agentos.bridge.wiki.HttpWikiBridgeClient;
import com.example.border.agentos.bridge.wiki.WikiBridgeClient;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.client.RestTemplate;

/**
 * 数字员工运行时装配：把知识桥、客户域执行器、后置校验守卫与检查点存储组合为单一入口。
 *
 * <p>为什么集中装配：跨服务地址、密钥与默认回查规则是部署决策，不能散落在业务代码中。
 */
@Configuration
@ConditionalOnProperty(name = "agentos.digital-employee.enabled", havingValue = "true", matchIfMissing = false)
public class DigitalEmployeeConfiguration {

  /** 知识主题常量。 */
  private static final String VIP_TOPIC = "vip-upgrade";

  /** 默认签权主体。 */
  private static final String DEFAULT_ACTOR = "agentos-runtime";

  /** 默认签权角色。 */
  private static final String DEFAULT_ROLE = "editor";

  /** 默认 CRM 同步状态键。 */
  private static final String CRM_STATE_KEY_SUFFIX = ":crm_synced_level";

  /** 默认补偿动作。 */
  private static final String COMPENSATION_ACTION = "RevertChangeLevel";

  /**
   * 构造知识桥。
   *
   * @param baseUri wiki-service 地址
   * @param signingKey HMAC 签名密钥
   * @return 知识桥客户端
   */
  @Bean
  public WikiBridgeClient wikiBridgeClient(
      @Value("${agentos.wiki.base-uri:http://wiki-service:8081}") String baseUri,
      @Value("${agentos.wiki.signing-key:}") String signingKey) {
    return new HttpWikiBridgeClient(new RestTemplate(), baseUri, signingKey, DEFAULT_ACTOR, DEFAULT_ROLE);
  }

  /**
   * 构造客户 VIP 域动作执行器。
   *
   * @param baseUri ontology-platform 地址
   * @param signingKey 签名密钥
   * @return 客户域执行器
   */
  @Bean
  public C001ActionExecutor c001ActionExecutor(
      @Value("${agentos.ontology.base-uri:http://ontology-platform:8080}") String baseUri,
      @Value("${agentos.ontology.signing-key:}") String signingKey) {
    return new HttpC001ActionExecutor(new RestTemplate(), baseUri, signingKey, DEFAULT_ACTOR, DEFAULT_ROLE);
  }

  /**
   * 构造任务检查点存储。
   *
   * @param dataSource 数据源
   * @return JDBC 存储
   */
  @Bean
  public DigitalEmployeeTaskStore digitalEmployeeTaskStore(DataSource dataSource) {
    return new JdbcDigitalEmployeeTaskStore(dataSource);
  }

  /**
   * 构造业务状态回写器。
   *
   * @param dataSource 数据源
   * @return JDBC 回写器
   */
  @Bean
  public BusinessStateWriter businessStateWriter(DataSource dataSource) {
    return new JdbcBusinessStateWriter(dataSource);
  }

  /**
   * 构造运行时，并幂等注册 ChangeLevel 后置校验规则。
   *
   * <p>为什么启动时注册默认规则：没有规则时守卫只能返回 NOT_CONFIGURED，
   * 而 C001 验收要求真实回读并禁止把未校验当作成功。
   *
   * @param wikiBridge 知识桥
   * @param taskStore 任务存储
   * @param stateReader 业务状态回读
   * @param stateWriter 业务状态回写
   * @param ruleRegistry 规则存储
   * @param compensator 补偿执行
   * @param actionExecutor 客户域执行器
   * @return 数字员工运行时
   */
  @Bean
  public DigitalEmployeeRuntime digitalEmployeeRuntime(
      WikiBridgeClient wikiBridge,
      DigitalEmployeeTaskStore taskStore,
      BusinessStateReader stateReader,
      BusinessStateWriter stateWriter,
      PostconditionRuleRegistry ruleRegistry,
      ActionCompensator compensator,
      C001ActionExecutor actionExecutor,
      io.github.itaudio.agentplatform.spi.planning.Planner planner,
      RolePackCatalog rolePackCatalog) {
    String defaultTenant = "default";
    ruleRegistry.save(defaultTenant, new com.example.border.agentos.spi.postcondition.PostconditionRule(
        "ChangeLevel", "customer:C001" + CRM_STATE_KEY_SUFFIX, "VIP",
        true, COMPENSATION_ACTION));
    ActionPostconditionGuard guard =
        new ActionPostconditionGuard(ruleRegistry, stateReader, compensator);
    // P1：规划走语义 Planner，默认启用客户 VIP 运营岗（L2：审批跟随资格判定，与阶段1行为一致）。
    DigitalEmployeeRolePack defaultPack = rolePackCatalog
        .find(RolePackCatalog.CUSTOMER_VIP_OPERATOR).orElse(null);
    return new DigitalEmployeeRuntime(wikiBridge, taskStore, stateReader, stateWriter,
        ruleRegistry, guard, actionExecutor, planner, rolePackCatalog, defaultPack);
  }
}
