// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\fde\FdeService.java
package com.example.border.agentos.app.fde;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FDE 现场画像与遥测服务。
 *
 * <p>画像按 (tenant, siteId) 幂等更新；遥测只追加、无修改/删除路径。
 * 进程内租户隔离存储（本变更），JDBC 迁移登记后续。
 */
public class FdeService {

  /** 存储模式标注。 */
  public static final String STORAGE_MODE = "in-memory";

  private final Map<String, Map<String, SiteProfile>> profilesByTenant =
      new ConcurrentHashMap<>(16);
  private final Map<String, List<TelemetryEvent>> telemetryByTenant =
      new ConcurrentHashMap<>(16);

  /** 现场画像。 */
  public record SiteProfile(
      String siteId, String customerName, String environment, String industry, String notes) {}

  /** 遥测事件（只追加）。 */
  public record TelemetryEvent(
      String eventType, String target, String detail, Instant occurredAt) {}

  /** 登记/幂等更新现场画像。 */
  public SiteProfile upsertSiteProfile(String tenantId, SiteProfile profile) {
    if (profile == null || isBlank(profile.siteId())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "siteId 不能为空");
    }
    if (isBlank(profile.customerName())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "customerName 不能为空");
    }
    if (isBlank(profile.environment())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "environment 不能为空");
    }
    String t = tenantId == null ? "" : tenantId;
    profilesByTenant
        .computeIfAbsent(t, k -> new ConcurrentHashMap<>(16))
        .put(profile.siteId(), profile);
    return profile;
  }

  /** 列出本租户画像。 */
  public List<SiteProfile> listSiteProfiles(String tenantId) {
    Map<String, SiteProfile> profiles =
        profilesByTenant.getOrDefault(tenantId == null ? "" : tenantId, Map.of());
    return new ArrayList<>(profiles.values());
  }

  /** 单查画像；跨租户或不存在统一 404。 */
  public SiteProfile getSiteProfile(String tenantId, String siteId) {
    SiteProfile profile =
        profilesByTenant.getOrDefault(tenantId == null ? "" : tenantId, Map.of()).get(siteId);
    if (profile == null) {
      throw new BridgeException(AgentOsErrorCode.RESOURCE_NOT_FOUND, "现场画像不存在: " + siteId);
    }
    return profile;
  }

  /** 追加遥测事件；occurredAt 为空时服务端补齐当前时间。 */
  public TelemetryEvent appendTelemetry(String tenantId, TelemetryEvent event) {
    if (event == null || isBlank(event.eventType())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "eventType 不能为空");
    }
    TelemetryEvent stored = event.occurredAt() == null
        ? new TelemetryEvent(event.eventType(), event.target(), event.detail(), Instant.now())
        : event;
    String t = tenantId == null ? "" : tenantId;
    List<TelemetryEvent> events =
        telemetryByTenant.computeIfAbsent(t, k -> new ArrayList<>());
    synchronized (events) {
      events.add(stored);
    }
    return stored;
  }

  /** 检索本租户遥测，可按 eventType 过滤。 */
  public List<TelemetryEvent> listTelemetry(String tenantId, String eventType) {
    List<TelemetryEvent> events =
        telemetryByTenant.getOrDefault(tenantId == null ? "" : tenantId, List.of());
    synchronized (events) {
      if (eventType == null || eventType.isBlank()) {
        return List.copyOf(events);
      }
      return events.stream().filter(e -> eventType.equals(e.eventType())).toList();
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
