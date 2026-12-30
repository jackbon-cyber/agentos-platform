// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\FdeController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.fde.FdeService;
import com.example.border.agentos.app.security.SessionTenantFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * FDE 现场画像与遥测接口（遥测只追加，无修改/删除端点）。
 */
@RestController
@RequestMapping("/api/agentos/fde")
public class FdeController {

  private final FdeService fdeService;

  public FdeController(FdeService fdeService) {
    this.fdeService = fdeService;
  }

  /** 登记/幂等更新现场画像。 */
  @PostMapping("/site-profile")
  public ResponseEntity<FdeService.SiteProfile> upsertSiteProfile(
      @RequestBody FdeService.SiteProfile profile, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(fdeService.upsertSiteProfile(tenant(servletRequest), profile));
  }

  /** 列出本租户现场画像。 */
  @GetMapping("/site-profile")
  public ResponseEntity<List<FdeService.SiteProfile>> listSiteProfiles(
      HttpServletRequest servletRequest) {
    return ResponseEntity.ok(fdeService.listSiteProfiles(tenant(servletRequest)));
  }

  /** 单查现场画像（跨租户 404）。 */
  @GetMapping("/site-profile/{siteId}")
  public ResponseEntity<FdeService.SiteProfile> getSiteProfile(
      @PathVariable String siteId, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(fdeService.getSiteProfile(tenant(servletRequest), siteId));
  }

  /** 追加遥测事件。 */
  @PostMapping("/telemetry")
  public ResponseEntity<FdeService.TelemetryEvent> appendTelemetry(
      @RequestBody FdeService.TelemetryEvent event, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(fdeService.appendTelemetry(tenant(servletRequest), event));
  }

  /** 检索本租户遥测，可按类型过滤。 */
  @GetMapping("/telemetry")
  public ResponseEntity<List<FdeService.TelemetryEvent>> listTelemetry(
      @RequestParam(required = false) String eventType, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(fdeService.listTelemetry(tenant(servletRequest), eventType));
  }

  private String tenant(HttpServletRequest request) {
    Object value = request.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    if (value == null) {
      throw new IllegalStateException("请求缺少已认证租户");
    }
    return value.toString();
  }
}
