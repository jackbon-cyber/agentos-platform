// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\DigitalEmployeeP1Configuration.java
package com.example.border.agentos.app.digitalemployee;

import com.example.border.agentos.app.security.oidc.IdpAuthenticator;
import com.example.border.agentos.bridge.ontology.action.AuthorizationChecker;
import io.github.itaudio.agentplatform.spi.planning.Planner;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * P1 装配：语义规划器、岗位包目录与统一鉴权面。
 *
 * <p>与阶段 1 的 {@link DigitalEmployeeConfiguration} 同开关：
 * 未启用数字员工时不注册，避免改变既有控制面行为（ADR-0008 加法原则）。
 */
@Configuration
@ConditionalOnProperty(name = "agentos.digital-employee.enabled", havingValue = "true", matchIfMissing = false)
public class DigitalEmployeeP1Configuration {

  /** 语义规划器（实现既有 Planner 端口）。 @return planner */
  @Bean
  public Planner semanticPlanner() {
    return new SemanticPlanner();
  }

  /** 岗位包目录。 @return catalog */
  @Bean
  public RolePackCatalog rolePackCatalog() {
    return new RolePackCatalog();
  }

  /**
   * 统一鉴权面：OIDC 用户轨 + 岗位包动作授权的单判定点。
   *
   * @param idpAuthenticator 既有 IdP 认证端口
   * @param rolePackCatalog 岗位包目录
   * @param productionMode 是否生产模式（演示 IdP 在此被拒）
   * @return 统一鉴权服务
   */
  @Bean
  public UnifiedAuthService unifiedAuthService(
      IdpAuthenticator idpAuthenticator,
      RolePackCatalog rolePackCatalog,
      @Value("${agentos.auth.production:false}") boolean productionMode) {
    List<AuthorizationChecker> checkers = rolePackCatalog.list().stream()
        .map(RolePackAuthorizationChecker::new)
        .map((AuthorizationChecker checker) -> checker)
        .toList();
    return new UnifiedAuthService(idpAuthenticator, checkers, productionMode);
  }
}
