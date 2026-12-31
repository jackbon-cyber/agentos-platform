// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\fde\EvaluationDashboardService.java
package com.example.border.agentos.app.fde;

import com.example.border.agentos.release.ReleaseRepository;
import com.example.border.agentos.release.ReleaseService;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一评估看板读模型：把评估运行、现场遥测与发布/灰度状态聚合为一个租户视图。
 *
 * <p>为什么在后端聚合而不是前端拼三个接口：租户隔离与空值语义只写一遍，
 * 前端只负责展示，避免每个页面各拼一套口径。
 */
public final class EvaluationDashboardService {

  private final EvalLabService evalLabService;
  private final FdeService fdeService;
  private final ReleaseRepository releaseRepository;

  /**
   * 构造看板服务。
   *
   * @param evalLabService 评估服务
   * @param fdeService 现场服务
   * @param releaseRepository 发布存储端口
   */
  public EvaluationDashboardService(
      EvalLabService evalLabService, FdeService fdeService, ReleaseRepository releaseRepository) {
    if (evalLabService == null || fdeService == null || releaseRepository == null) {
      throw new IllegalArgumentException("看板依赖不能为空");
    }
    this.evalLabService = evalLabService;
    this.fdeService = fdeService;
    this.releaseRepository = releaseRepository;
  }

  /** 看板视图。 */
  public record EvaluationDashboard(
      String tenantId,
      int evalRunCount,
      int totalSamples,
      int passedSamples,
      double passRate,
      Map<String, Integer> telemetryByType,
      String currentVersion,
      Integer currentCanaryPercent) {
    /** 构造并冻结遥测计数。 */
    public EvaluationDashboard {
      telemetryByType = telemetryByType == null ? Map.of() : Map.copyOf(telemetryByType);
    }
  }

  /**
   * 聚合本租户看板（空数据返回零值，不报错）。
   *
   * @param tenantId 已认证租户
   * @param artifactId 制品标识（为空则不查发布状态）
   * @param environment 环境（为空则不查发布状态）
   * @return 看板视图
   */
  public EvaluationDashboard dashboard(String tenantId, String artifactId, ReleaseEnvironment environment) {
    String tenant = tenantId == null ? "" : tenantId;
    List<EvalLabService.EvalRunRecord> runs = evalLabService.list(tenant);
    int total = runs.stream().mapToInt(EvalLabService.EvalRunRecord::total).sum();
    int passed = runs.stream().mapToInt(EvalLabService.EvalRunRecord::passed).sum();
    double passRate = total == 0 ? 0.0 : (double) passed / (double) total;

    Map<String, Integer> telemetryByType = new LinkedHashMap<>(16);
    for (FdeService.TelemetryEvent event : fdeService.listTelemetry(tenant, null)) {
      telemetryByType.merge(event.eventType(), 1, Integer::sum);
    }

    String currentVersion = null;
    Integer currentCanaryPercent = null;
    if (artifactId != null && !artifactId.isBlank() && environment != null) {
      ReleaseRecord current = new ReleaseService(releaseRepository, "dashboard-query")
          .current(artifactId, environment)
          .orElse(null);
      if (current != null) {
        currentVersion = current.version();
        currentCanaryPercent = current.canaryPercent();
      }
    }
    return new EvaluationDashboard(
        tenant, runs.size(), total, passed, passRate, telemetryByType,
        currentVersion, currentCanaryPercent);
  }

  /** 校验环境参数（看板接口把空 artifact 视为不查发布，给了 artifact 必须给环境）。 */
  public static ReleaseEnvironment requireEnvironment(String artifactId, String environmentName) {
    if (artifactId == null || artifactId.isBlank()) {
      return null;
    }
    if (environmentName == null || environmentName.isBlank()) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "environment 不能为空");
    }
    try {
      return ReleaseEnvironment.valueOf(environmentName.trim());
    } catch (IllegalArgumentException exception) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "未知 environment: " + environmentName);
    }
  }
}
