// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\DigitalEmployeeP1Controller.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.digitalemployee.DigitalEmployeeRolePack;
import com.example.border.agentos.app.digitalemployee.RolePackCatalog;
import com.example.border.agentos.app.digitalemployee.UnifiedAuthService;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.bridge.wiki.WikiBridgeClient;
import io.github.itaudio.agentplatform.spi.planning.ExecutionPlan;
import io.github.itaudio.agentplatform.spi.planning.Planner;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * P1 入口：岗位包查询、语义规划、统一鉴权判定与 Wiki Lint 桥接。
 *
 * <p>为什么独立控制器而非改既有 C001 控制器：既有 {@code POST /c001} 契约保持字节兼容，
 * P1 能力全部走新路径（ADR-0008 加法隔离）。租户只取已认证上下文，绝不采信请求体。
 */
@RestController
@ConditionalOnBean({Planner.class, RolePackCatalog.class, UnifiedAuthService.class, WikiBridgeClient.class})
@RequestMapping("/api/agentos/digital-employee")
public class DigitalEmployeeP1Controller {

  private final Planner planner;
  private final RolePackCatalog rolePackCatalog;
  private final UnifiedAuthService unifiedAuthService;
  private final WikiBridgeClient wikiBridge;

  /**
   * 构造控制器。
   *
   * @param planner 规划端口
   * @param rolePackCatalog 岗位包目录
   * @param unifiedAuthService 统一鉴权面
   * @param wikiBridge 知识桥
   */
  public DigitalEmployeeP1Controller(
      Planner planner, RolePackCatalog rolePackCatalog,
      UnifiedAuthService unifiedAuthService, WikiBridgeClient wikiBridge) {
    this.planner = planner;
    this.rolePackCatalog = rolePackCatalog;
    this.unifiedAuthService = unifiedAuthService;
    this.wikiBridge = wikiBridge;
  }

  /** 岗位包清单。 @return 岗位包列表 */
  @GetMapping("/role-packs")
  public List<Map<String, Object>> listRolePacks() {
    return rolePackCatalog.list().stream().map(DigitalEmployeeP1Controller::toMap).toList();
  }

  /**
   * 按编码查岗位包。
   *
   * @param roleCode 岗位编码
   * @return 岗位包
   */
  @GetMapping("/role-packs/{roleCode}")
  public Map<String, Object> rolePack(@PathVariable String roleCode) {
    return rolePackCatalog.find(roleCode)
        .map(DigitalEmployeeP1Controller::toMap)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "岗位包不存在: " + roleCode));
  }

  /**
   * 语义规划。
   *
   * @param body 含 session_id、instruction_id、goal
   * @param request HTTP 请求（含已认证租户）
   * @return 执行计划
   */
  @PostMapping("/plan")
  public Map<String, Object> plan(@RequestBody Map<String, Object> body, HttpServletRequest request) {
    String tenant = tenantOf(request);
    ExecutionPlan plan = planner.plan(new Planner.PlanRequest(
        tenant,
        String.valueOf(body.getOrDefault("session_id", "session-default")),
        String.valueOf(body.getOrDefault("instruction_id", "instruction-default")),
        String.valueOf(body.getOrDefault("goal", "")),
        List.of()));
    return Map.of("plan_id", plan.planId(), "tenant_id", plan.tenantId(),
        "session_id", plan.sessionId(), "instruction_id", plan.instructionId(),
        "steps", plan.stepIds());
  }

  /**
   * 统一鉴权判定（失败关闭，返回理由码）。
   *
   * @param body 含 track、submitted_user_id、credential、action_id
   * @param request HTTP 请求
   * @return 判定结果
   */
  @PostMapping("/authz/decide")
  public Map<String, Object> decide(@RequestBody Map<String, Object> body, HttpServletRequest request) {
    UnifiedAuthService.AuthDecision decision = unifiedAuthService.decide(
        String.valueOf(body.getOrDefault("track", "")),
        tenantOf(request),
        body.get("submitted_user_id") == null ? null : String.valueOf(body.get("submitted_user_id")),
        body.get("credential") == null ? null : String.valueOf(body.get("credential")),
        body.get("action_id") == null ? null : String.valueOf(body.get("action_id")));
    Map<String, Object> result = new LinkedHashMap<>(16);
    result.put("allowed", decision.allowed());
    result.put("track", decision.track() == null ? null : decision.track().name());
    result.put("reason", decision.reason());
    result.put("user_id", decision.userId());
    result.put("workspace_id", decision.workspaceId());
    result.put("role", decision.role());
    return result;
  }

  /**
   * Wiki Lint 桥接。
   *
   * @param body 含 documents
   * @param request HTTP 请求
   * @return Lint 报告
   */
  @PostMapping("/lint")
  @SuppressWarnings("unchecked")
  public Map<String, Object> lint(@RequestBody Map<String, Object> body, HttpServletRequest request) {
    Object documents = body.get("documents");
    List<String> docs = documents instanceof List<?> many
        ? many.stream().map(String::valueOf).toList() : List.of();
    return wikiBridge.lintDocuments(tenantOf(request), docs);
  }

  private static String tenantOf(HttpServletRequest request) {
    Object tenant = request.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    return tenant == null ? "null" : String.valueOf(tenant);
  }

  private static Map<String, Object> toMap(DigitalEmployeeRolePack pack) {
    Map<String, Object> view = new LinkedHashMap<>(16);
    view.put("role_code", pack.roleCode());
    view.put("role_name", pack.roleName());
    view.put("responsibilities", pack.responsibilities());
    view.put("knowledge_topics", pack.knowledgeTopics());
    view.put("skills", pack.skills());
    view.put("tools", pack.tools());
    view.put("permitted_actions", pack.permittedActions());
    view.put("workflow_steps", pack.workflowSteps());
    view.put("autonomy_level", pack.autonomyLevel().name());
    view.put("kpi_targets", pack.kpiTargets().stream()
        .map(kpi -> Map.of("name", kpi.name(), "unit", kpi.unit(), "target_value", kpi.targetValue()))
        .toList());
    return view;
  }
}
