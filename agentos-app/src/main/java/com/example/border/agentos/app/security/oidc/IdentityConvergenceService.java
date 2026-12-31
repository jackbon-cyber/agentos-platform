// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\IdentityConvergenceService.java
package com.example.border.agentos.app.security.oidc;

/**
 * IdP 收敛状态：把“当前用哪种身份模式、离统一 IdP 还差什么”收敛为一个可读判定。
 *
 * <p>为什么只报状态不改认证行为：演示模式是本地运行的合法选择，
 * 收敛指的是运维能一眼看清是否已切到真实 IdP，并非偷偷改变登录语义。
 */
public final class IdentityConvergenceService {

  /** 已收敛：真实 IdP 校验凭据。 */
  public static final String VERDICT_CONVERGED = "CONVERGED";
  /** 仅演示：不校验凭据，禁止当作生产身份面。 */
  public static final String VERDICT_DEMO_ONLY = "DEMO_ONLY";

  private final IdpAuthenticator authenticator;
  private final boolean productionMode;

  /**
   * 构造收敛服务。
   *
   * @param authenticator IdP 认证端口
   * @param productionMode 是否处于生产模式口径
   */
  public IdentityConvergenceService(IdpAuthenticator authenticator, boolean productionMode) {
    if (authenticator == null) {
      throw new IllegalArgumentException("IdP 认证端口不能为空");
    }
    this.authenticator = authenticator;
    this.productionMode = productionMode;
  }

  /**
   * 收敛状态视图。
   *
   * @param modeDescription 当前认证模式说明
   * @param enforcesCredentials 是否真正校验凭据
   * @param demoAccountCount 演示账号数
   * @param verdict CONVERGED 或 DEMO_ONLY
   * @param productionReady 强校验且生产模式时为真
   */
  public record IdentityStatus(
      String modeDescription,
      boolean enforcesCredentials,
      int demoAccountCount,
      String verdict,
      boolean productionReady) {}

  /** 取当前收敛状态。 @return 状态视图 */
  public IdentityStatus status() {
    boolean enforces = authenticator.enforcesCredentials();
    return new IdentityStatus(
        authenticator.describe(),
        enforces,
        authenticator.demoAccounts().size(),
        enforces ? VERDICT_CONVERGED : VERDICT_DEMO_ONLY,
        enforces && productionMode);
  }
}
