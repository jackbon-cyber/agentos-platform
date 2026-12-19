// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\AuthorizationChecker.java
package com.example.border.agentos.bridge.ontology.action;

/** 授权检查扩展点。 */
public interface AuthorizationChecker {

  /**
   * 判断主体是否可执行指定动作。
   *
   * @param tenantId 租户标识
   * @param actionId 动作标识
   * @return 有权限返回 {@code true}
   */
  boolean authorized(String tenantId, String actionId);
}
