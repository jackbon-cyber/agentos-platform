// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\fde\InMemoryEvalRunStore.java
package com.example.border.agentos.app.fde;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** 进程内评估存储：仅供单元测试与本地开发，重启丢失是已知且如实标注的。 */
public final class InMemoryEvalRunStore implements EvalRunStore {

  public static final String MODE = "in-memory";

  private final Map<String, EvalLabService.EvalRunRecord> runsById = new ConcurrentHashMap<>(16);

  @Override
  public String mode() {
    return MODE;
  }

  @Override
  public void save(String tenantId, EvalLabService.EvalRunRecord record) {
    runsById.put(record.runId(), record);
  }

  @Override
  public List<EvalLabService.EvalRunRecord> list(String tenantId) {
    String t = tenantId == null ? "" : tenantId;
    return runsById.values().stream()
        .filter(r -> t.equals(r.tenantId()))
        .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
        .toList();
  }

  @Override
  public Optional<EvalLabService.EvalRunRecord> get(String tenantId, String runId) {
    if (runId == null) {
      return Optional.empty();
    }
    EvalLabService.EvalRunRecord record = runsById.get(runId);
    String t = tenantId == null ? "" : tenantId;
    return record != null && t.equals(record.tenantId()) ? Optional.of(record) : Optional.empty();
  }
}
