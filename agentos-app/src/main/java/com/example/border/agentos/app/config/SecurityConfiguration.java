// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\SecurityConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.security.TenantResolver;
import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 安全装配。
 *
 * <p>为什么复用上游 platform-security 而不是自建登录：
 * 会话、租户作用域与授权判定已在上游实现并有测试覆盖，
 * 自建会形成第二份口径，且租户推导规则容易与上游分叉。
 */
@Configuration
public class SecurityConfiguration {

  /** 默认演示账号的 Workspace。 */
  private static final String DEMO_WORKSPACE = "ws-a";

  /** 默认演示账号的租户。 */
  private static final String DEMO_TENANT = "tenant-a";

  /**
   * SSO 服务。
   *
   * <p>演示账号仅用于本地运行；真实部署由 IdP 网关完成协议适配。
   *
   * @return SSO 服务
   */
  @Bean
  public SsoService ssoService() {
    SsoService ssoService = new SsoService();
    ssoService.registerIdpAccount("demo-user", DEMO_WORKSPACE, "OPERATOR");
    return ssoService;
  }

  /**
   * 租户注册表。
   *
   * @return 注册表
   */
  @Bean
  public TenantRegistry tenantRegistry() {
    TenantRegistry registry = new TenantRegistry();
    registry.register(DEMO_TENANT, "演示租户");
    registry.createWorkspace(DEMO_WORKSPACE, com.example.border.platform.model.TenantId.of(DEMO_TENANT));
    return registry;
  }

  /**
   * 请求级租户上下文。
   *
   * @return 上下文
   */
  @Bean
  public TenantContext tenantContext() {
    return new TenantContext();
  }

  /**
   * 租户解析器。
   *
   * @param ssoService SSO 服务
   * @param tenantRegistry 注册表
   * @param tenantContext 上下文
   * @return 解析器
   */
  @Bean
  public TenantResolver tenantResolver(
      SsoService ssoService, TenantRegistry tenantRegistry, TenantContext tenantContext) {
    return new TenantResolver(ssoService, tenantRegistry, tenantContext);
  }

  /**
   * 会话表。
   *
   * @return 令牌到会话的并发映射
   */
  @Bean
  public Map<String, Session> sessionByToken() {
    return new ConcurrentHashMap<>();
  }

  /**
   * 注册租户过滤器。
   *
   * @param ssoService SSO 服务
   * @param tenantResolver 解析器
   * @param sessionByToken 会话表
   * @return 过滤器注册
   */
  @Bean
  public FilterRegistrationBean<SessionTenantFilter> sessionTenantFilter(
      SsoService ssoService, TenantResolver tenantResolver, Map<String, Session> sessionByToken) {
    FilterRegistrationBean<SessionTenantFilter> registration = new FilterRegistrationBean<>();
    registration.setFilter(new SessionTenantFilter(ssoService, tenantResolver, sessionByToken));
    registration.addUrlPatterns("/api/agentos/*");
    registration.setOrder(1);
    return registration;
  }
}
