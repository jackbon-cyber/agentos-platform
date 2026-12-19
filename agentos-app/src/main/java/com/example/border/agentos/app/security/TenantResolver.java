// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\TenantResolver.java
package com.example.border.agentos.app.security;

import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoException;
import com.example.border.platform.security.sso.SsoService;
import java.time.Instant;
import java.util.Map;

/**
 * 从已认证会话推导请求租户。
 *
 * <p>为什么租户不能来自请求体或请求头：
 * 只要采信客户端自报的租户，隔离就退化为「客户端说了算」，
 * 任何调用方都能读写其他租户的数据。租户只能由服务端会话的 Workspace 归属推导。
 */
public class TenantResolver {

  private final SsoService ssoService;
  private final TenantRegistry tenantRegistry;
  private final TenantContext tenantContext;

  /**
   * 构造解析器。
   *
   * @param ssoService SSO 服务
   * @param tenantRegistry 租户注册表
   * @param tenantContext 请求级租户上下文
   */
  public TenantResolver(
      SsoService ssoService, TenantRegistry tenantRegistry, TenantContext tenantContext) {
    if (ssoService == null || tenantRegistry == null || tenantContext == null) {
      throw new IllegalArgumentException("SSO 服务、租户注册表与上下文不能为空");
    }
    this.ssoService = ssoService;
    this.tenantRegistry = tenantRegistry;
    this.tenantContext = tenantContext;
  }

  /**
   * 校验会话并解析租户。
   *
   * @param session 已认证会话
   * @param now 当前时间
   * @return 租户标识
   */
  public TenantId resolve(Session session, Instant now) {
    return resolve(session, now, Map.of());
  }

  /**
   * 校验会话并解析租户，忽略客户端自报的租户。
   *
   * @param session 已认证会话
   * @param now 当前时间
   * @param clientHeaders 客户端请求头；仅用于说明其被忽略，不参与判定
   * @return 租户标识
   */
  public TenantId resolve(Session session, Instant now, Map<String, String> clientHeaders) {
    if (session == null) {
      throw new IllegalArgumentException("请求必须携带已认证会话");
    }
    try {
      ssoService.validate(session, now);
    } catch (SsoException exception) {
      // 统一转成 IllegalArgumentException，由 Web 层映射为 401/403，
      // 避免上游异常类型泄漏到协议层。
      throw new IllegalArgumentException(exception.getMessage(), exception);
    }
    // clientHeaders 刻意不读取：保留参数只为表达「即使传了也不采信」。
    return tenantRegistry.tenantOfWorkspace(session.workspaceId());
  }

  /**
   * 在当前租户作用域内执行。
   *
   * @param tenantId 已解析租户
   * @param body 处理逻辑
   * @param <T> 返回类型
   * @return 处理结果
   */
  public <T> T callInTenant(TenantId tenantId, java.util.function.Supplier<T> body) {
    return tenantContext.callInTenant(tenantId, body);
  }
}
