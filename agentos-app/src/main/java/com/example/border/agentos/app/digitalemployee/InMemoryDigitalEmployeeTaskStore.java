// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\InMemoryDigitalEmployeeTaskStore.java
package com.example.border.agentos.app.digitalemployee;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** 单元测试用任务检查点存储：按租户与任务标识隔离。 */
public final class InMemoryDigitalEmployeeTaskStore implements DigitalEmployeeTaskStore {

  private final Map<String, TaskState> states = new ConcurrentHashMap<>(16);

  @Override
  public Optional<TaskState> find(String tenantId, String taskId) {
    return Optional.ofNullable(states.get(key(tenantId, taskId)));
  }

  @Override
  public TaskState create(String tenantId, String taskId, String customerCode, String idempotencyKey) {
    TaskState state = new TaskState(taskId, tenantId, customerCode, idempotencyKey, "CREATED", 0);
    states.putIfAbsent(key(tenantId, taskId), state);
    return states.get(key(tenantId, taskId));
  }

  @Override
  public void checkpoint(
      TaskState state, String status, int step,
      String approvalId, String verification, String compensationNote) {
    states.put(key(state.tenantId(), state.taskId()),
        new TaskState(state.taskId(), state.tenantId(), state.customerCode(),
            state.idempotencyKey(), status, step));
  }

  private static String key(String tenantId, String taskId) {
    return tenantId + ":" + taskId;
  }
}
