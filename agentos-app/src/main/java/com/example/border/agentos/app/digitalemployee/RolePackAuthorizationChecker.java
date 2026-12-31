// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\RolePackAuthorizationChecker.java
package com.example.border.agentos.app.digitalemployee;

import com.example.border.agentos.bridge.ontology.action.AuthorizationChecker;

/**
 * 岗位包授权检查：实现既有 {@link AuthorizationChecker} 端口。
 *
 * <p>为什么绑定单个岗位包：该端口签名只有租户与动作，
 * 主体本身（哪个员工/岗位）在装配时确定；多岗位场景为每岗各建一个 checker 实例，
 * 由 {@link UnifiedAuthService} 聚合判定。
 */
public final class RolePackAuthorizationChecker implements AuthorizationChecker {

  private final DigitalEmployeeRolePack rolePack;

  /**
   * 构造检查器。
   *
   * @param rolePack 岗位包（不可为空）
   */
  public RolePackAuthorizationChecker(DigitalEmployeeRolePack rolePack) {
    if (rolePack == null) {
      throw new IllegalArgumentException("岗位包不能为空");
    }
    this.rolePack = rolePack;
  }

  @Override
  public boolean authorized(String tenantId, String actionId) {
    return tenantId != null && !tenantId.isBlank() && rolePack.authorizes(actionId);
  }

  /** 绑定的岗位包。 @return 岗位包 */
  public DigitalEmployeeRolePack rolePack() {
    return rolePack;
  }
}
