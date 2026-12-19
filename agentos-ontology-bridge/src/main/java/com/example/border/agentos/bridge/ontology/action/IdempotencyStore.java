// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\IdempotencyStore.java
package com.example.border.agentos.bridge.ontology.action;

/**
 * 幂等键存储。
 *
 * <p>为什么要持久化：带副作用的动作一旦重复执行就无法撤销。
 * 内存存储在进程重启后失效，会导致重放。
 */
public interface IdempotencyStore {

  /**
   * 尝试占用幂等键。
   *
   * @param tenantId 租户标识
   * @param idempotencyKey 幂等键
   * @param actionId 动作标识
   * @return 首次占用返回 {@code true}；键已存在返回 {@code false}
   */
  boolean tryAcquire(String tenantId, String idempotencyKey, String actionId);
}
