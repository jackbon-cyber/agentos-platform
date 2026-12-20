// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\BusinessStateReader.java
package com.example.border.agentos.bridge.ontology.action;

import java.util.Optional;

/**
 * 业务状态回读端口。
 *
 * <p>为什么用 {@code Optional} 而不是返回 {@code null} 或空字符串：
 * 「状态不存在」与「状态存在但值为空」是三种完全不同的判定（ABSENT / MISMATCH / VERIFIED），
 * 用空值表达不存在会让三者无法区分。
 */
public interface BusinessStateReader {

  /**
   * 读取业务状态。
   *
   * @param tenantId 租户标识
   * @param stateKey 状态键
   * @return 状态值；不存在时为空
   */
  Optional<String> read(String tenantId, String stateKey);
}
