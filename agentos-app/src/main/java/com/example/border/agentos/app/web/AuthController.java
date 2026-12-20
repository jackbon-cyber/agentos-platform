// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\AuthController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.security.SessionFactory;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.security.oidc.ClaimMapper;
import com.example.border.agentos.app.security.oidc.IdpAuthenticator;
import com.example.border.agentos.app.security.oidc.OidcException;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录入口。
 *
 * <p>为什么登录端点本身不要求会话：它是获取会话的唯一途径，
 * 但必须放在过滤器放行名单中，否则形成循环依赖。
 *
 * <p>为什么登录要写共享存储：会话存在进程内时，下一个请求被路由到别的实例就会 401。
 */
@RestController
@RequestMapping("/api/agentos/auth")
public class AuthController {

  private static final org.slf4j.Logger LOGGER =
      org.slf4j.LoggerFactory.getLogger(AuthController.class);

  private final SessionStore sessionStore;
  private final TenantRegistry tenantRegistry;
  private final IdpAuthenticator idpAuthenticator;
  private final SessionFactory sessionFactory;

  /**
   * 构造控制器。
   *
   * @param sessionStore 共享会话存储
   * @param tenantRegistry 租户注册表（由工作空间推导租户）
   * @param idpAuthenticator IdP 认证端口
   * @param sessionFactory 会话签发工厂
   */
  public AuthController(
      SessionStore sessionStore,
      TenantRegistry tenantRegistry,
      IdpAuthenticator idpAuthenticator,
      SessionFactory sessionFactory) {
    this.sessionStore = sessionStore;
    this.tenantRegistry = tenantRegistry;
    this.idpAuthenticator = idpAuthenticator;
    this.sessionFactory = sessionFactory;
  }

  /**
   * 登录并返回会话令牌。
   *
   * <p>身份先由 IdP 认证端口确定，再据此签发会话。
   * 顺序不可颠倒：先签发后校验等于先给权限再检查。
   *
   * @param request 登录请求
   * @return 令牌与租户归属
   */
  @PostMapping("/login")
  public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest request) {
    ClaimMapper.MappedIdentity identity;
    try {
      identity = idpAuthenticator.authenticate(request.userId(), request.idpToken());
    } catch (OidcException exception) {
      // 只记录原因，不返回给调用方：区分「签名错」与「过期」会帮助攻击者。
      LOGGER.warn("登录认证失败: reason={}, detail={}", exception.reason(), exception.getMessage());
      return unauthorized();
    }

    try {
      // 用已认证身份签发平台会话：IdP 令牌不直接作为会话令牌，
      // 否则无法通过平台登出撤销（见 SessionFactory 的说明）。
      Session session =
          sessionFactory.issue(
              identity.userId(), identity.workspaceId(), identity.role(), idpAuthenticator.describe());
      String tenantId = tenantRegistry.tenantOfWorkspace(session.workspaceId()).value();
      sessionStore.save(new LoginSession(
          session.token(),
          session.userId(),
          session.workspaceId(),
          session.role(),
          session.provider(),
          tenantId,
          session.expiresAt()));
      return ResponseEntity.ok(Map.of(
          "token", session.token(),
          "userId", session.userId(),
          "workspaceId", session.workspaceId(),
          "role", session.role(),
          "expiresAt", session.expiresAt().toString(),
          "header", SessionTenantFilter.SESSION_HEADER));
    } catch (RuntimeException exception) {
      // 登录失败不透露账号是否存在：消息统一，避免账号枚举。
      LOGGER.warn("登录失败: {}", exception.getMessage());
      return unauthorized();
    }
  }

  /**
   * 登出。
   *
   * <p>撤销必须落到共享存储，否则登出只在处理该请求的实例上生效。
   *
   * @param request 令牌
   * @return 空响应
   */
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(@RequestBody TokenRequest request) {
    sessionStore.revoke(request.token());
    return ResponseEntity.noContent().build();
  }

  private static ResponseEntity<Map<String, Object>> unauthorized() {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(Map.of("code", "UNAUTHORIZED", "message", "登录失败"));
  }

  /**
   * 登录请求。
   *
   * @param userId 用户标识
   * @param idpToken IdP 令牌
   */
  public record LoginRequest(String userId, String idpToken) {}

  /**
   * 令牌请求。
   *
   * @param token 会话令牌
   */
  public record TokenRequest(String token) {}
}
