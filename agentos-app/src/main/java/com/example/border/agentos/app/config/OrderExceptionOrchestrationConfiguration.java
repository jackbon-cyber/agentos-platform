package com.example.border.agentos.app.config;

import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;

/**
 * FDE 控制面 HTTP 编排装配。
 *
 * <p>仅在显式配置 {@code agentos.ontology.remote.base-uri} 时启用；
 * 配置缺失时不暴露编排端点，避免静默回退到本地占位执行器。
 */
@Configuration
public class OrderExceptionOrchestrationConfiguration {

  /** 控制面主体标识默认值。 */
  private static final String DEFAULT_ACTOR = "fde-control-plane";

  /** 默认 HTTP 超时（毫秒）。 */
  private static final int DEFAULT_TIMEOUT_MILLIS = 5000;

  /**
   * 语义后端 HTTP 网关。
   *
   * @param baseUri 语义后端基址
   * @param signingKey 与语义后端共享的 HMAC 签名密钥
   * @param actor 控制面主体标识
   * @param timeoutMillis 超时（毫秒）
   * @return 网关实例
   */
  @Bean
  @ConditionalOnProperty(name = "agentos.ontology.remote.base-uri")
  public OntologyHttpGateway ontologyHttpGateway(
      @Value("${agentos.ontology.remote.base-uri}") String baseUri,
      @Value("${agentos.ontology.remote.signing-key:}") String signingKey,
      @Value("${agentos.ontology.remote.actor:" + DEFAULT_ACTOR + "}") String actor,
      @Value("${agentos.ontology.remote.timeout-millis:" + DEFAULT_TIMEOUT_MILLIS + "}")
          int timeoutMillis) {
    return new OntologyHttpGateway(baseUri, signingKey, actor, timeoutMillis);
  }
}
