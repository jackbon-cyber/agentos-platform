// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\PreconditionChecker.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.dto.BridgeActionRequest;

/** 前置条件检查扩展点。 */
public interface PreconditionChecker {

  /**
   * 判断动作的前置条件是否满足。
   *
   * @param request 动作请求
   * @return 满足返回 {@code true}
   */
  boolean satisfied(BridgeActionRequest request);
}
