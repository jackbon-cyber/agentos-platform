// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\UnifiedAuthService.java
package com.example.border.agentos.app.digitalemployee;

import com.example.border.agentos.app.security.oidc.IdpAuthenticator;
import com.example.border.agentos.bridge.ontology.action.AuthorizationChecker;
import java.util.List;
import java.util.Locale;

/**
 * 统一鉴权面：用户轨（OIDC）与服务轨（HMAC）收敛到一个判定点。
 *
 * <p>为什么双轨并存而非用 OIDC 替换 HMAC：wiki/ontology 服务间 HMAC 契约有生产路径 IT 依赖，
 * ADR-0008 要求双轨；统一的是“判定与拒绝理由”，不是把两种凭据硬并为一种。
 *
 * <p>失败关闭：认证异常、未知轨、生产模式演示 IdP、无授权 checker 命中——一律拒绝并给出理由。
 */
public final class UnifiedAuthService {

  /** 鉴权轨。 */
  public enum AuthTrack { OIDC_USER, HMAC_SERVICE }

  /**
   * 统一判定结果。
   *
   * @param allowed 是否放行
   * @param track 实际轨（未知轨为 null）
   * @param reason 判定理由码
   * @param userId 已认证用户（用户轨）
   * @param workspaceId 已认证工作空间（用户轨）
   * @param role 已认证角色（用户轨）
   */
  public record AuthDecision(
      boolean allowed, AuthTrack track, String reason, String userId, String workspaceId, String role) {}

  private final IdpAuthenticator idpAuthenticator;
  private final List<AuthorizationChecker> checkers;
  private final boolean productionMode;

  /**
   * 构造统一鉴权服务。
   *
   * @param idpAuthenticator 用户轨认证端口
   * @param checkers 动作授权检查点列表
   * @param productionMode 是否生产模式（演示 IdP 在此模式被拒）
   */
  public UnifiedAuthService(
      IdpAuthenticator idpAuthenticator, List<AuthorizationChecker> checkers, boolean productionMode) {
    if (idpAuthenticator == null) {
      throw new IllegalArgumentException("IdP 认证端口不能为空");
    }
    this.idpAuthenticator = idpAuthenticator;
    this.checkers = checkers == null ? List.of() : List.copyOf(checkers);
    this.productionMode = productionMode;
  }

  /**
   * 用户轨判定：先认证（失败关闭），生产模式拒绝演示 IdP，再过动作授权。
   *
   * @param tenantId 租户
   * @param submittedUserId 声称的用户
   * @param credential 凭据
   * @param actionId 动作
   * @return 判定结果（不抛异常）
   */
  public AuthDecision decideUser(String tenantId, String submittedUserId, String credential, String actionId) {
    if (productionMode && !idpAuthenticator.enforcesCredentials()) {
      return deny(AuthTrack.OIDC_USER, "DEMO_IDP_NOT_ALLOWED_IN_PRODUCTION");
    }
    var identity = authenticateQuietly(submittedUserId, credential);
    if (identity == null) {
      return deny(AuthTrack.OIDC_USER, "AUTHENTICATION_FAILED");
    }
    if (!isAuthorized(tenantId, actionId)) {
      return new AuthDecision(false, AuthTrack.OIDC_USER, "ACTION_NOT_AUTHORISED",
          identity.userId(), identity.workspaceId(), identity.role());
    }
    return new AuthDecision(true, AuthTrack.OIDC_USER, "ALLOWED",
        identity.userId(), identity.workspaceId(), identity.role());
  }

  /**
   * 服务轨判定：HMAC 轨的凭据已在桥接层验签，这里只做主体与动作授权。
   *
   * @param tenantId 租户
   * @param actor 服务主体
   * @param actionId 动作
   * @return 判定结果
   */
  public AuthDecision decideService(String tenantId, String actor, String actionId) {
    if (actor == null || actor.isBlank()) {
      return deny(AuthTrack.HMAC_SERVICE, "SERVICE_ACTOR_MISSING");
    }
    if (!isAuthorized(tenantId, actionId)) {
      return deny(AuthTrack.HMAC_SERVICE, "ACTION_NOT_AUTHORISED");
    }
    return new AuthDecision(true, AuthTrack.HMAC_SERVICE, "ALLOWED", actor, null, "SERVICE");
  }

  /**
   * 按轨名字符串判定；未知轨失败关闭。
   *
   * @param trackName 轨名（大小写不敏感）
   * @param tenantId 租户
   * @param submittedUserId 用户轨声称用户 / 服务轨主体
   * @param credential 凭据（服务轨可为空，验签在桥接层）
   * @param actionId 动作
   * @return 判定结果
   */
  public AuthDecision decide(String trackName, String tenantId, String submittedUserId,
      String credential, String actionId) {
    AuthTrack track = parseTrack(trackName);
    if (track == null) {
      return deny(null, "UNKNOWN_AUTH_TRACK");
    }
    return track == AuthTrack.OIDC_USER
        ? decideUser(tenantId, submittedUserId, credential, actionId)
        : decideService(tenantId, submittedUserId, actionId);
  }

  /**
   * 解析轨名。
   *
   * @param trackName 轨名
   * @return 轨（未知为空）
   */
  public static AuthTrack parseTrack(String trackName) {
    if (trackName == null || trackName.isBlank()) {
      return null;
    }
    try {
      return AuthTrack.valueOf(trackName.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException exception) {
      return null;
    }
  }

  private boolean isAuthorized(String tenantId, String actionId) {
    return checkers.stream().anyMatch(checker -> checker.authorized(tenantId, actionId));
  }

  private com.example.border.agentos.app.security.oidc.ClaimMapper.MappedIdentity authenticateQuietly(
      String submittedUserId, String credential) {
    try {
      return idpAuthenticator.authenticate(submittedUserId, credential);
    } catch (RuntimeException exception) {
      return null;
    }
  }

  private static AuthDecision deny(AuthTrack track, String reason) {
    return new AuthDecision(false, track, reason, null, null, null);
  }
}
