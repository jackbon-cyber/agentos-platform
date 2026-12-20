// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\SessionTenantFilter.java
package com.example.border.agentos.app.security;

import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.platform.model.TenantId;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 认证并解析租户的过滤器。
 *
 * <p>为什么用过滤器而不是在控制器里判断：
 * 任何新增端点都必须自动受保护。写在控制器里意味着
 * 「忘记加」就会默默多出一个无鉴权入口。
 *
 * <p>为什么不读取请求头中的 tenant：
 * 租户只能由服务端会话推导，采信客户端自报值会让隔离失效。
 */
public class SessionTenantFilter extends OncePerRequestFilter {

  /** 会话令牌请求头。 */
  public static final String SESSION_HEADER = "X-AgentOS-Session";

  /** 请求属性：已解析租户。 */
  public static final String TENANT_ATTRIBUTE = "agentos.resolvedTenant";

  /** 请求属性：当前操作者（会话中的用户），供发布等高风险操作记录审计。 */
  public static final String OPERATOR_ATTRIBUTE = "agentos.operator";

  /** 无需鉴权的路径前缀。 */
  private static final String[] PUBLIC_PATHS = {
    "/api/agentos/health", "/api/agentos/auth/login", "/api/agentos/auth/logout"
  };

  private final SsoService ssoService;
  private final TenantResolver tenantResolver;
  private final SessionStore sessionStore;

  /**
   * 构造过滤器。
   *
   * @param ssoService SSO 服务
   * @param tenantResolver 租户解析器
   * @param sessionStore 共享会话存储（多副本一致）
   */
  public SessionTenantFilter(
      SsoService ssoService, TenantResolver tenantResolver, SessionStore sessionStore) {
    this.ssoService = ssoService;
    this.tenantResolver = tenantResolver;
    this.sessionStore = sessionStore;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {

    // OPTIONS 必须放行：浏览器的跨域预检不携带自定义请求头，否则前端永远无法发起请求。
    if (isPublic(request)) {
      chain.doFilter(request, response);
      return;
    }

    String token = request.getHeader(SESSION_HEADER);
    if (token == null || token.isBlank()) {
      reject(response, HttpStatus.UNAUTHORIZED, "缺少会话令牌");
      return;
    }

    // 会话来自共享存储：任一实例签发的令牌在任一实例都可用，登出也在所有实例生效。
    LoginSession loginSession = sessionStore.find(token).orElse(null);
    if (loginSession == null) {
      reject(response, HttpStatus.UNAUTHORIZED, "会话无效");
      return;
    }
    Session session = new Session(
        loginSession.token(),
        loginSession.userId(),
        loginSession.workspaceId(),
        loginSession.role(),
        loginSession.provider(),
        loginSession.expiresAt());

    try {
      TenantId tenantId = tenantResolver.resolve(session, Instant.now());
      // 解析结果放入请求属性，供后续环节使用；请求体中的 tenantId 不再被采信。
      request.setAttribute(TENANT_ATTRIBUTE, tenantId.value());
      request.setAttribute(OPERATOR_ATTRIBUTE, session.userId());
      tenantResolver.callInTenant(tenantId, () -> {
        try {
          chain.doFilter(request, response);
        } catch (IOException | ServletException exception) {
          throw new FilterChainFailure(exception);
        }
        return null;
      });
    } catch (IllegalArgumentException exception) {
      reject(response, HttpStatus.FORBIDDEN, exception.getMessage());
    } catch (FilterChainFailure failure) {
      // 下游异常必须原样抛出，否则容器无法正确处理响应。
      if (failure.getCause() instanceof IOException io) {
        throw io;
      }
      throw (ServletException) failure.getCause();
    }
  }

  private boolean isPublic(HttpServletRequest request) {
    if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
      return true;
    }
    String path = request.getRequestURI();
    for (String prefix : PUBLIC_PATHS) {
      if (path.startsWith(prefix)) {
        return true;
      }
    }
    return false;
  }

  private void reject(HttpServletResponse response, HttpStatus status, String message)
      throws IOException {
    response.setStatus(status.value());
    response.setContentType("application/json;charset=UTF-8");
    // 认证失败统一返回 UNAUTHORIZED：区分「无令牌」与「令牌无效」会帮助攻击者探测。
    response.getWriter().write(
        "{\"code\":\"UNAUTHORIZED\",\"message\":\"" + message + "\"}");
  }

  /** 用于把受检异常穿过滤链 lambda。 */
  private static final class FilterChainFailure extends RuntimeException {
    FilterChainFailure(Throwable cause) {
      super(cause);
    }
  }
}
