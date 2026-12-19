// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\AuthController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.security.SessionTenantFilter;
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

  private final SsoService ssoService;
  private final SessionStore sessionStore;
  private final TenantRegistry tenantRegistry;

  /**
   * 构造控制器。
   *
   * @param ssoService SSO 服务
   * @param sessionStore 共享会话存储
   * @param tenantRegistry 租户注册表（由工作空间推导租户）
   */
  public AuthController(
      SsoService ssoService, SessionStore sessionStore, TenantRegistry tenantRegistry) {
    this.ssoService = ssoService;
    this.sessionStore = sessionStore;
    this.tenantRegistry = tenantRegistry;
  }

  /**
   * 登录并返回会话令牌。
   *
   * @param request 登录请求
   * @return 令牌与租户归属
   */
  @PostMapping("/login")
  public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest request) {
    try {
      Session session = ssoService.login(request.userId(), request.idpToken());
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
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Map.of("code", "UNAUTHORIZED", "message", "登录失败"));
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
    ssoService.logout(request.token());
    sessionStore.revoke(request.token());
    return ResponseEntity.noContent().build();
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
