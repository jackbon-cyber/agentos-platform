// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\DigitalEmployeeTaskStore.java
package com.example.border.agentos.app.digitalemployee;

import java.util.Map;
import java.util.Optional;

/**
 * 数字员工任务检查点存储端口。
 *
 * <p>为什么独立成端口：续跑语义要求任务状态在中断后仍可读取，
 * 单元测试用内存实现，生产使用 PostgreSQL 实现（RLS 按租户隔离）。
 */
public interface DigitalEmployeeTaskStore {

  /** 任务状态快照。 */
  record TaskState(
      String taskId, String tenantId, String customerCode, String idempotencyKey,
      String status, int checkpointStep) {
  }

  /**
   * 按任务标识读取状态。
   *
   * @param tenantId 租户标识
   * @param taskId 任务标识
   * @return 任务状态，不存在为空
   */
  Optional<TaskState> find(String tenantId, String taskId);

  /**
   * 创建或恢复任务。
   *
   * @param tenantId 租户标识
   * @param taskId 任务标识
   * @param customerCode 客户编号
   * @param idempotencyKey 幂等键
   * @return 任务状态
   */
  TaskState create(String tenantId, String taskId, String customerCode, String idempotencyKey);

  /**
   * 推进检查点。
   *
   * @param state 任务状态
   * @param status 当前状态
   * @param step 已完成的步骤号
   * @param approvalId 审批单号，可为空
   * @param verification 后置校验结论，可为空
   * @param compensationNote 补偿说明，可为空
   */
  void checkpoint(
      TaskState state, String status, int step,
      String approvalId, String verification, String compensationNote);
}
