// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\OidcProperties.java
package com.example.border.agentos.app.security.oidc;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OIDC 接入配置。
 *
 * <p>为什么需要显式的 {@code mode} 而不是「配置了 issuer 就自动启用」：
 * 自动启用会让一次配置遗漏变成静默放行。模式必须显式声明，
 * 且 {@link Mode#OIDC} 下缺少必需配置时启动即失败，而不是回退到演示账号。
 *
 * @param mode 认证模式
 * @param issuer 允许的签发者（必须精确匹配）
 * @param clientId 期望的受众之一
 * @param jwksUri 公钥地址；为空时由 issuer 的 discovery 文档获取
 * @param clockSkew 允许的时钟偏移
 * @param jwksCacheTtl 公钥缓存时间
 * @param workspaceClaim 携带 Workspace 的声明名
 * @param roleClaim 携带角色的声明名
 * @param groupToWorkspace 组名到 Workspace 的映射（当 Workspace 声明缺失时使用）
 * @param groupToRole 组名到角色的映射
 */
public record OidcProperties(
    Mode mode,
    String issuer,
    String clientId,
    String jwksUri,
    Duration clockSkew,
    Duration jwksCacheTtl,
    String workspaceClaim,
    String roleClaim,
    Map<String, String> groupToWorkspace,
    Map<String, String> groupToRole) {

  /** 认证模式。 */
  public enum Mode {
    /** 演示模式：不校验 IdP 令牌，仅用于本地运行。 */
    DEMO,
    /** 生产模式：必须校验 OIDC 令牌。 */
    OIDC
  }

  /** 默认时钟偏移：IdP 与本机时间不完全一致，过严会误杀合法令牌。 */
  public static final Duration DEFAULT_SKEW = Duration.ofSeconds(60);

  /** 默认公钥缓存：过短会频繁请求 IdP，过长会延迟密钥轮换生效。 */
  public static final Duration DEFAULT_JWKS_TTL = Duration.ofMinutes(5);

  /**
   * 校验配置自洽性。
   *
   * @throws IllegalStateException OIDC 模式下缺少必需配置
   */
  public void validate() {
    if (mode != Mode.OIDC) {
      return;
    }
    if (isBlank(issuer) || isBlank(clientId)) {
      // 缺 issuer 或 audience 时校验形同虚设：任何 IdP 签发的令牌都会被接受。
      throw new IllegalStateException("OIDC 模式必须配置 agentos.idp.issuer 与 agentos.idp.client-id");
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  /**
   * 构造默认配置（演示模式）。
   *
   * @return 配置
   */
  public static OidcProperties demo() {
    return new OidcProperties(
        Mode.DEMO,
        null,
        null,
        null,
        DEFAULT_SKEW,
        DEFAULT_JWKS_TTL,
        "workspace_id",
        "role",
        new LinkedHashMap<>(),
        new LinkedHashMap<>());
  }

  /**
   * 规范化组映射，缺省时返回空映射而不是 null。
   *
   * @param mapping 原始映射
   * @return 非空映射
   */
  public static Map<String, String> orEmpty(Map<String, String> mapping) {
    return mapping == null ? Map.of() : Map.copyOf(mapping);
  }

  /**
   * 声明名缺省处理。
   *
   * @param value 原始值
   * @param fallback 缺省值
   * @return 生效值
   */
  public static String orDefault(String value, String fallback) {
    return isBlank(value) ? fallback : value;
  }

  /**
   * 组声明可能出现的名称，按优先级尝试。
   *
   * @return 声明名列表
   */
  public List<String> groupClaimNames() {
    return List.of("groups", "group", "roles");
  }
}
