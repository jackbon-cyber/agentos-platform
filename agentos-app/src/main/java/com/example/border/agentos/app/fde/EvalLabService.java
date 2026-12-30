// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\fde\EvalLabService.java
package com.example.border.agentos.app.fde;

import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Evaluation Lab 服务：经桥接链真实产出后按期望关键词规则判定。
 *
 * <p>为什么不直连 agent-platform 评估服务：复用已验证的桥接链可避免新契约与双份口径；
 * 单条失败只记入该样本明细，不中断整批、不假成功。
 */
public class EvalLabService {

  /** 存储模式标注：本阶段进程内存储，重启丢失须如实告知调用方。 */
  public static final String STORAGE_MODE = "in-memory";

  private final OntologyContextAdapter contextAdapter;
  private final Map<String, EvalRunRecord> runsById = new ConcurrentHashMap<>(16);

  public EvalLabService(OntologyContextAdapter contextAdapter) {
    if (contextAdapter == null) {
      throw new IllegalArgumentException("上下文适配器不能为空");
    }
    this.contextAdapter = contextAdapter;
  }

  /** 评估样本。 */
  public record EvalSample(
      String sampleId, String workspaceId, String task, String expectedKeyword,
      Map<String, Object> parameters) {
    public EvalSample {
      parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
    }
  }

  /** 运行请求。 */
  public record EvalRunRequest(List<EvalSample> samples) {
    public EvalRunRequest {
      samples = samples == null ? List.of() : List.copyOf(samples);
    }
  }

  /** 单样本结果。 */
  public record EvalSampleResult(
      String sampleId, boolean passed, String actualSummary, String errorCode,
      String errorMessage) {}

  /** 运行记录。 */
  public record EvalRunRecord(
      String runId, String tenantId, Instant createdAt, int total, int passed,
      List<EvalSampleResult> results, String storageMode) {
    public EvalRunRecord {
      results = results == null ? List.of() : List.copyOf(results);
    }
  }

  /**
   * 运行评估。
   *
   * @param tenantId 会话租户（隔离键，忽略客户端自报）
   * @param request 样本集
   * @return 运行记录
   */
  public EvalRunRecord run(String tenantId, EvalRunRequest request) {
    if (request == null || request.samples().isEmpty()) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "samples 不能为空");
    }
    boolean anyTask = request.samples().stream()
        .anyMatch(s -> s != null && s.task() != null && !s.task().isBlank());
    if (!anyTask) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "样本缺少 task");
    }
    List<EvalSampleResult> results = new ArrayList<>();
    for (EvalSample sample : request.samples()) {
      results.add(evaluate(tenantId, sample));
    }
    long passed = results.stream().filter(EvalSampleResult::passed).count();
    EvalRunRecord record = new EvalRunRecord(
        UUID.randomUUID().toString(), tenantId, Instant.now(),
        results.size(), (int) passed, results, STORAGE_MODE);
    runsById.put(record.runId(), record);
    return record;
  }

  private EvalSampleResult evaluate(String tenantId, EvalSample sample) {
    String sampleId = sample == null || sample.sampleId() == null ? "" : sample.sampleId();
    if (sample == null || sample.task() == null || sample.task().isBlank()) {
      return new EvalSampleResult(sampleId, false, "",
          AgentOsErrorCode.INVALID_REQUEST.name(), "样本缺少 task");
    }
    try {
      BridgeContextResponse response = contextAdapter.build(new BridgeContextRequest(
          tenantId, sample.workspaceId(), sample.task(), sample.parameters()));
      String text = summarize(response);
      boolean passed = sample.expectedKeyword() == null || sample.expectedKeyword().isBlank()
          || text.toLowerCase().contains(sample.expectedKeyword().toLowerCase());
      return new EvalSampleResult(sampleId, passed, truncate(text), null, null);
    } catch (BridgeException e) {
      return new EvalSampleResult(sampleId, false, "",
          e.errorCode().name(), e.getMessage());
    } catch (RuntimeException e) {
      return new EvalSampleResult(sampleId, false, "",
          AgentOsErrorCode.UPSTREAM_FAILURE.name(), e.getMessage());
    }
  }

  private static String summarize(BridgeContextResponse r) {
    StringBuilder sb = new StringBuilder();
    sb.append(r.workspaceId()).append(' ').append(r.modelVersion()).append(' ');
    sb.append(String.join(" ", r.stages())).append(' ');
    sb.append(String.join(" ", r.rules())).append(' ');
    r.objects().forEach(o -> sb.append(o.id()).append(' ').append(o.type()).append(' ')
        .append(o.properties()).append(' '));
    r.evidence().forEach(e -> sb.append(e.subject()).append(' ').append(e.source()).append(' '));
    return sb.toString();
  }

  private static String truncate(String text) {
    return text.length() <= 300 ? text : text.substring(0, 300);
  }

  /** 按租户列出运行记录（最新在前由存储顺序保证：按创建时间倒序）。 */
  public List<EvalRunRecord> list(String tenantId) {
    String t = tenantId == null ? "" : tenantId;
    return runsById.values().stream()
        .filter(r -> t.equals(r.tenantId()))
        .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
        .toList();
  }

  /** 按租户取详情；跨租户或不存在统一 404，避免存在性探测。 */
  public EvalRunRecord get(String tenantId, String runId) {
    EvalRunRecord record = runId == null ? null : runsById.get(runId);
    String t = tenantId == null ? "" : tenantId;
    if (record == null || !t.equals(record.tenantId())) {
      throw new BridgeException(AgentOsErrorCode.RESOURCE_NOT_FOUND, "评估运行不存在: " + runId);
    }
    return record;
  }
}
