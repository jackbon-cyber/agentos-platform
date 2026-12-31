// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\SecurityConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.app.security.SessionFactory;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.security.TenantResolver;
import com.example.border.agentos.app.security.oidc.ClaimMapper;
import com.example.border.agentos.app.security.oidc.DemoIdpAuthenticator;
import com.example.border.agentos.app.security.oidc.IdpAuthenticator;
import com.example.border.agentos.app.security.oidc.IdentityConvergenceService;
import com.example.border.agentos.app.security.oidc.JwksHttpKeySource;
import com.example.border.agentos.app.security.oidc.JwksKeySource;
import com.example.border.agentos.app.security.oidc.OidcIdpAuthenticator;
import com.example.border.agentos.app.security.oidc.OidcProperties;
import com.example.border.agentos.app.security.oidc.OidcTokenVerifier;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.SsoService;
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

  /** 默认演示账号。 */
  private static final String DEMO_USER = "demo-user";

  /** 默认演示角色。 */
  private static final String DEMO_ROLE = "OPERATOR";

  /**
   * IdP 配置。
   *
   * <p>默认演示模式；生产必须以 {@code agentos.idp.mode=oidc} 显式开启，
   * 并配置 issuer 与 client-id，否则启动失败（见 {@link OidcProperties#validate()}）。
   *
   * @return 配置
   */
  @Bean
  public OidcProperties oidcProperties(
      @org.springframework.beans.factory.annotation.Value("${agentos.idp.mode:demo}") String mode,
      @org.springframework.beans.factory.annotation.Value("${agentos.idp.issuer:}") String issuer,
      @org.springframework.beans.factory.annotation.Value("${agentos.idp.client-id:}") String clientId,
      @org.springframework.beans.factory.annotation.Value("${agentos.idp.jwks-uri:}") String jwksUri,
      @org.springframework.beans.factory.annotation.Value("${agentos.idp.workspace-claim:workspace_id}")
          String workspaceClaim,
      @org.springframework.beans.factory.annotation.Value("${agentos.idp.role-claim:role}")
          String roleClaim) {
    OidcProperties properties =
        new OidcProperties(
            "oidc".equalsIgnoreCase(mode) ? OidcProperties.Mode.OIDC : OidcProperties.Mode.DEMO,
            issuer,
            clientId,
            jwksUri,
            OidcProperties.DEFAULT_SKEW,
            OidcProperties.DEFAULT_JWKS_TTL,
            workspaceClaim,
            roleClaim,
            java.util.Map.of(),
            java.util.Map.of());
    properties.validate();
    return properties;
  }

  /**
   * 时钟。
   *
   * @return UTC 时钟
   */
  @Bean
  public java.time.Clock clock() {
    return java.time.Clock.systemUTC();
  }

  /**
   * 会话签发工厂。
   *
   * @param clock 时钟
   * @return 工厂
   */
  @Bean
  public SessionFactory sessionFactory(java.time.Clock clock) {
    return new SessionFactory(clock);
  }

  /**
   * IdP 认证端口。
   *
   * @param properties 配置
   * @param clock 时钟
   * @return 认证器；演示模式下不校验凭据
   */
  @Bean
  public IdpAuthenticator idpAuthenticator(OidcProperties properties, java.time.Clock clock) {
    if (properties.mode() == OidcProperties.Mode.OIDC) {
      String jwksUri =
          properties.jwksUri() == null || properties.jwksUri().isBlank()
              ? properties.issuer().replaceAll("/$", "") + "/.well-known/jwks.json"
              : properties.jwksUri();
      JwksKeySource keySource =
          new JwksHttpKeySource(java.net.URI.create(jwksUri), properties.jwksCacheTtl(), clock);
      return new OidcIdpAuthenticator(
          new OidcTokenVerifier(properties, keySource, clock), new ClaimMapper(properties));
    }
    return new DemoIdpAuthenticator(
        java.util.Map.of(
            DEMO_USER,
            new ClaimMapper.MappedIdentity(DEMO_USER, DEMO_WORKSPACE, DEMO_ROLE)));
  }

  /**
   * IdP 收敛状态服务（只报告，不改认证行为）。
   *
   * @param authenticator 既有 IdP 认证端口
   * @param productionMode 是否生产模式口径（agentos.auth.production）
   * @return 收敛服务
   */
  @Bean
  public IdentityConvergenceService identityConvergenceService(
      IdpAuthenticator authenticator,
      @org.springframework.beans.factory.annotation.Value("${agentos.auth.production:false}")
          boolean productionMode) {
    return new IdentityConvergenceService(authenticator, productionMode);
  }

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
    ssoService.registerIdpAccount(DEMO_USER, DEMO_WORKSPACE, DEMO_ROLE);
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
   * 注册租户过滤器。
   *
   * @param ssoService SSO 服务
   * @param tenantResolver 解析器
   * @param sessionStore 共享会话存储
   * @return 过滤器注册
   */
  @Bean
  public FilterRegistrationBean<SessionTenantFilter> sessionTenantFilter(
      SsoService ssoService, TenantResolver tenantResolver, SessionStore sessionStore) {
    FilterRegistrationBean<SessionTenantFilter> registration = new FilterRegistrationBean<>();
    registration.setFilter(new SessionTenantFilter(ssoService, tenantResolver, sessionStore));
    registration.addUrlPatterns("/api/agentos/*");
    registration.setOrder(1);
    return registration;
  }
}
