// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\fde\EvalRunStore.java
package com.example.border.agentos.app.fde;

import java.util.List;
import java.util.Optional;

/**
 * 评估运行存储端口：服务规则与存储介质解耦。
 *
 * <p>为什么抽端口：进程内存只适合测试/本地，生产需要重启不丢的持久化；
 * 服务逻辑（打分、隔离、404 语义）只写一次，切换实现只改装配点。
 */
public interface EvalRunStore {

  /** 存储模式标识，如 {@code jdbc}、{@code in-memory}，如实写入运行记录。 */
  String mode();

  /**
   * 保存一次评估运行（不可变记录）。
   *
   * @param tenantId 租户隔离键
   * @param record 运行记录
   */
  void save(String tenantId, EvalLabService.EvalRunRecord record);

  /**
   * 按租户列出运行记录（最新在前）。
   *
   * @param tenantId 租户隔离键
   * @return 运行记录列表
   */
  List<EvalLabService.EvalRunRecord> list(String tenantId);

  /**
   * 按租户与运行标识取详情（跨租户不可见）。
   *
   * @param tenantId 租户隔离键
   * @param runId 运行标识
   * @return 运行记录，不存在或跨租户时为空
   */
  Optional<EvalLabService.EvalRunRecord> get(String tenantId, String runId);
}
