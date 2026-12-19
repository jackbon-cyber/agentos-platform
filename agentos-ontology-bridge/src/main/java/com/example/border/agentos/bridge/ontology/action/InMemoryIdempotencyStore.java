// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\InMemoryIdempotencyStore.java
package com.example.border.agentos.bridge.ontology.action;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存幂等存储 —— 仅用于单元测试与单进程演示。
 *
 * <p>为什么要显式命名：生产若误用内存实现，重启即失去幂等保证。
 * 类名带 {@code InMemory} 让误配在代码评审时可见。
 */
public class InMemoryIdempotencyStore implements IdempotencyStore {

  private final Set<String> keys = ConcurrentHashMap.newKeySet();

  @Override
  public boolean tryAcquire(String tenantId, String idempotencyKey, String actionId) {
    // 租户前缀不可省：不同租户使用相同幂等键是合法的。
    return keys.add(tenantId + ":" + idempotencyKey);
  }
}
