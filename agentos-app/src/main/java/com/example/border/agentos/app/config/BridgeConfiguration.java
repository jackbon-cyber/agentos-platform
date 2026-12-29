// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\BridgeConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.bridge.ontology.OntologyMcpAdapter;
import com.example.border.agentos.bridge.ontology.action.ActionPostconditionGuard;
import com.example.border.agentos.bridge.ontology.action.ActionCompensator;
import com.example.border.agentos.bridge.ontology.action.ActionValidationChain;
import com.example.border.agentos.bridge.ontology.action.AuthorizationChecker;
import com.example.border.agentos.bridge.ontology.action.BusinessStateReader;
import com.example.border.agentos.bridge.ontology.action.IdempotencyStore;
import com.example.border.agentos.bridge.ontology.action.OntologyActionAdapter;
import com.example.border.agentos.bridge.ontology.action.PostconditionRuleRegistry;
import com.example.border.agentos.bridge.ontology.action.PreconditionChecker;
import com.example.border.agentos.app.persistence.JdbcActionCompensator;
import com.example.border.agentos.app.persistence.JdbcBusinessStateReader;
import com.example.border.agentos.app.persistence.JdbcIdempotencyStore;
import com.example.border.agentos.app.persistence.JdbcPostconditionRuleRegistry;
import com.example.border.platform.action.ActionEngine;
import com.example.border.platform.action.ActionExecutor;
import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionResult;
import com.example.border.platform.action.ApprovalWorkflow;
import com.example.border.platform.action.InMemoryActionAudit;
import com.example.border.platform.action.ResultVerifier;
import com.example.border.platform.action.RiskAssessor;
import com.example.border.platform.agent.mcp.BusinessService;
import com.example.border.platform.agent.mcp.McpServer;
import com.example.border.platform.context.pipeline.ContextPackage;
import com.example.border.platform.context.pipeline.ContextPipeline;
import com.example.border.platform.context.pipeline.ContextRequest;
import com.example.border.platform.model.TenantRegistry;
import java.util.LinkedHashMap;
import java.util.Map;
import java.net.URI;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 桥接层装配。
 *
 * <p>为什么集中在一个配置类：装配关系（谁依赖谁、用哪个实现）是架构决策，
 * 分散到各处后就无法一眼看出「生产用的是内存实现还是数据库实现」。
 */
@Configuration
public class BridgeConfiguration {

  /** 默认 workspace。 */
  private static final String DEFAULT_WORKSPACE_ID = "ws-a";

  /** 默认模型版本。 */
  private static final String DEFAULT_MODEL_VERSION = "ontology-v3";

  /**
   * 上下文流水线。
   *
   * @return 流水线
   */
  @Bean
  public ContextPipeline contextPipeline() {
    return new ContextPipeline();
  }

  /**
   * 业务服务。
   *
   * <p>为什么在这里装配而不是在控制器里：REST、MCP、SDK 必须共用同一个实现，
   * 由容器保证单例，才能避免三份口径分叉。
   *
   * @param pipeline 上下文流水线
   * @param actionEngine 动作引擎
   * @return 业务服务
   */
  @Bean
  public BusinessService businessService(ContextPipeline pipeline, ActionEngine actionEngine) {
    return new BusinessService() {
      @Override
      public ContextPackage buildContext(Map<String, Object> arguments) {
        ContextRequest request = new ContextRequest(
            String.valueOf(arguments.getOrDefault("workspace_id", DEFAULT_WORKSPACE_ID)),
            String.valueOf(arguments.getOrDefault("task", "")),
            DEFAULT_MODEL_VERSION,
            arguments);
        return pipeline.build(request);
      }

      @Override
      public ActionOutcome executeAction(Map<String, Object> arguments) {
        ActionRequest request = new ActionRequest(
            String.valueOf(arguments.get("action_id")),
            String.valueOf(arguments.getOrDefault("idempotency_key", "")),
            arguments);
        return actionEngine.execute(request, Map.of(), () -> true);
      }
    };
  }

  /**
   * 动作引擎。
   *
   * <p>执行器是可替换的下游端口；默认实现只记录调用参数，
   * 真实企业系统由部署配置注入。
   *
   * <p>审批实现由配置决定：配置了 data-agent 审批地址与令牌时走远程账本，
   * 否则保持原有内存审批；核心引擎与校验链无需任何改动。
   *
   * @param approvals 审批工作流（远程或内存）
   * @return 动作引擎
   */
  @Bean
  public ActionEngine actionEngine(ApprovalWorkflow approvals,
      ObjectProvider<OntologyHttpGateway> gatewayProvider) {
    // 真实执行：配置了语义后端网关才执行，未配置显式失败，禁止本地回显成功冒充企业系统已落地。
    ActionExecutor executor = (ActionRequest request, Map<String, Object> context) -> {
      OntologyHttpGateway gateway = gatewayProvider.getIfAvailable();
      if (gateway == null) {
        throw new IllegalStateException(
            "未配置语义后端网关（agentos.ontology.remote.base-uri），桥接动作禁止本地占位执行");
      }
      String tenant = String.valueOf(context.getOrDefault("tenant_id", ""));
      if (tenant.isBlank() || "null".equals(tenant)) {
        throw new IllegalStateException("桥接动作缺少已认证租户，拒绝执行");
      }
      Map<String, Object> body = new LinkedHashMap<>(request.params());
      body.put("action_id", request.actionId());
      body.put("idempotency_key", request.idempotencyKey());
      Map<String, Object> outcome = gateway.executeAction(tenant, body);
      return new ActionResult(outcome);
    };
    return new ActionEngine(
        executor, new RiskAssessor(), approvals, new ResultVerifier(),
        new InMemoryActionAudit());
  }

  /**
   * 兼容入口：无网关的手工装配（单元测试）默认显式失败执行器。
   *
   * @param approvals 审批工作流
   * @return 动作引擎
   */
  public ActionEngine actionEngine(ApprovalWorkflow approvals) {
    return actionEngine(approvals, new ObjectProvider<OntologyHttpGateway>() {
      @Override public OntologyHttpGateway getObject() { return null; }
      @Override public OntologyHttpGateway getObject(Object... args) { return null; }
      @Override public OntologyHttpGateway getIfAvailable() { return null; }
      @Override public OntologyHttpGateway getIfUnique() { return null; }
      @Override public java.util.stream.Stream<OntologyHttpGateway> stream() {
        return java.util.stream.Stream.empty();
      }
      @Override public java.util.stream.Stream<OntologyHttpGateway> orderedStream() {
        return java.util.stream.Stream.empty();
      }
    });
  }

  /**
   * 审批工作流：按配置选择远程账本或内存降级实现。
   *
   * <p>为什么要显式 Bean 而不是在引擎里写 if：装配关系是部署决策，
   * 集中在本类才能一眼看出当前用的是远程还是内存审批。
   *
   * @param baseUri data-agent 基址；为空时使用内存实现
   * @param token data-agent 访问令牌
   * @param tenant data-agent 租户标识
   * @param category 补丁失败类别
   * @return 审批工作流
   */
  @Bean
  public ApprovalWorkflow approvalWorkflow(
      @Value("${agentos.approvals.remote.base-uri:}") String baseUri,
      @Value("${agentos.approvals.remote.token:}") String token,
      @Value("${agentos.approvals.remote.tenant:default}") String tenant,
      @Value("${agentos.approvals.remote.category:gate}") String category) {
    if (baseUri == null || baseUri.isBlank()) {
      return new ApprovalWorkflow();
    }
    return new RemoteApprovalWorkflow(
        URI.create(baseUri.trim()), token, tenant, category, RemoteApprovalWorkflow.DEFAULT_TIMEOUT);
  }

  /**
   * 回查规则存储。
   *
   * @param dataSource 数据源
   * @return 规则存储
   */
  @Bean
  public JdbcPostconditionRuleRegistry postconditionRuleRegistry(DataSource dataSource) {
    return new JdbcPostconditionRuleRegistry(dataSource);
  }

  /**
   * 业务状态回读。
   *
   * @param dataSource 数据源
   * @return 回读端口
   */
  @Bean
  public BusinessStateReader businessStateReader(DataSource dataSource) {
    return new JdbcBusinessStateReader(dataSource);
  }

  /**
   * 补偿执行。
   *
   * @param dataSource 数据源
   * @return 补偿端口
   */
  @Bean
  public ActionCompensator actionCompensator(DataSource dataSource) {
    return new JdbcActionCompensator(dataSource);
  }

  /**
   * 后置校验守卫。
   *
   * @param ruleRegistry 规则存储
   * @param stateReader 状态回读
   * @param compensator 补偿执行
   * @return 守卫
   */
  @Bean
  public ActionPostconditionGuard actionPostconditionGuard(
      PostconditionRuleRegistry ruleRegistry,
      BusinessStateReader stateReader,
      ActionCompensator compensator) {
    return new ActionPostconditionGuard(ruleRegistry, stateReader, compensator);
  }

  /**
   * MCP Server。
   *
   * @param businessService 业务服务
   * @return MCP 服务
   */
  @Bean
  public McpServer mcpServer(BusinessService businessService) {
    return new McpServer(businessService);
  }

  /**
   * 上下文适配器。
   *
   * @param pipeline 流水线
   * @param modelVersion 模型版本
   * @return 适配器
   */
  @Bean
  public OntologyContextAdapter ontologyContextAdapter(
      ContextPipeline pipeline,
      @Value("${agentos.ontology.model-version:ontology-v3}") String modelVersion) {
    return new OntologyContextAdapter(pipeline, modelVersion);
  }

  /**
   * MCP 适配器。
   *
   * @param mcpServer MCP 服务
   * @return 适配器
   */
  @Bean
  public OntologyMcpAdapter ontologyMcpAdapter(McpServer mcpServer) {
    return new OntologyMcpAdapter(mcpServer);
  }

  /**
   * 幂等存储。
   *
   * <p>为什么必须是数据库实现：内存实现在重启后失效，会导致带副作用的动作被重放。
   *
   * @param dataSource 数据源
   * @return 存储
   */
  @Bean
  public IdempotencyStore idempotencyStore(DataSource dataSource) {
    return new JdbcIdempotencyStore(dataSource);
  }

  /**
   * Action 校验链。
   *
   * @param idempotencyStore 幂等存储
   * @return 校验链
   */
  @Bean
  public ActionValidationChain actionValidationChain(
      AuthorizationChecker authorizationChecker,
      PreconditionChecker preconditionChecker,
      IdempotencyStore idempotencyStore) {
    return new ActionValidationChain(
        authorizationChecker, preconditionChecker, idempotencyStore);
  }

  /**
   * 授权检查。
   *
   * <p>阶段 0 的最小实现：租户存在即视为可执行。真实 RBAC 由上游提供，
   * 以 Bean 形式暴露是为了能在替换时不需要改动校验链。
   *
   * @return 授权检查
   */
  @Bean
  public AuthorizationChecker authorizationChecker(TenantRegistry tenantRegistry) {
    // 仅放行已注册且启用的租户；真实 RBAC 仍以 Bean 替换，不动校验链。
    return (tenantId, actionId) -> tenantRegistry != null && tenantRegistry.exists(tenantId);
  }

  /**
   * 前置条件检查。
   *
   * @return 前置条件检查
   */
  @Bean
  public PreconditionChecker preconditionChecker() {
    return request -> request.actionId() != null
        && !request.actionId().isBlank()
        && request.parameters() != null;
  }

  /**
   * Action 适配器。
   *
   * @param actionEngine 动作引擎
   * @param chain 校验链
   * @return 适配器
   */
  @Bean
  public OntologyActionAdapter ontologyActionAdapter(
      ActionEngine actionEngine,
      ActionValidationChain chain,
      ActionPostconditionGuard postconditionGuard) {
    return new OntologyActionAdapter(actionEngine, chain, postconditionGuard);
  }
}
