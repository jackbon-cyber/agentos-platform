// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\ReleaseController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.release.ReleaseAuditRecorder;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.release.CanaryPromotionService;
import com.example.border.agentos.release.CanaryRouter;
import com.example.border.agentos.release.CanaryRouting;
import com.example.border.agentos.release.ReleaseRepository;
import com.example.border.agentos.release.ReleaseService;
import com.example.border.agentos.spi.release.ArtifactVersion;
import com.example.border.agentos.spi.release.ArtifactVersionRequest;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import com.example.border.agentos.spi.release.ReleaseRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 制品发布中心接口。
 *
 * <p>为什么写端点用 POST 且语义是「追加」：发布记录只追加不修改，
 * 回滚也是一次追加，因此不存在 PUT/DELETE，与审计的只追加原则一致。
 *
 * <p>为什么操作者来自请求属性而不是请求体：操作者必须由服务端会话决定，
 * 采信客户端自报的操作者会让审计失去意义。
 */
@RestController
@RequestMapping("/api/agentos/releases")
public class ReleaseController {

  private final ReleaseRepository repository;
  private final ReleaseAuditRecorder auditRecorder;

  /**
   * 构造控制器。
   *
   * @param repository 发布存储
   * @param auditRecorder 发布审计记录器
   */
  public ReleaseController(ReleaseRepository repository, ReleaseAuditRecorder auditRecorder) {
    this.repository = repository;
    this.auditRecorder = auditRecorder;
  }

  /**
   * 登记制品版本。
   *
   * @param request 版本请求
   * @param servletRequest 当前请求（取操作者）
   * @return 已保存版本
   */
  @PostMapping("/versions")
  public ResponseEntity<ArtifactVersion> registerVersion(
      @RequestBody ArtifactVersionRequest request, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(service(servletRequest).registerVersion(request));
  }

  /**
   * 列出制品版本。
   *
   * @param artifactId 制品标识
   * @return 版本列表
   */
  @GetMapping("/versions")
  public ResponseEntity<List<ArtifactVersion>> listVersions(@RequestParam String artifactId) {
    return ResponseEntity.ok(repository.listVersions(artifactId));
  }

  /**
   * 发布版本到环境。
   *
   * @param request 发布请求
   * @param servletRequest 当前请求（取操作者）
   * @return 发布记录
   */
  @PostMapping
  public ResponseEntity<ReleaseRecord> release(
      @RequestBody ReleaseRequest request, HttpServletRequest servletRequest) {
    return ResponseEntity.ok(service(servletRequest).release(request));
  }

  /**
   * 查询某环境的生效版本。
   *
   * <p>为什么用 204 而不是 404 表示「从未发布」：未发布是一个合法的空状态，
   * 而不是「资源不存在」的错误。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @return 生效记录或 204
   */
  @GetMapping("/current")
  public ResponseEntity<ReleaseRecord> current(
      @RequestParam String artifactId, @RequestParam ReleaseEnvironment environment) {
    Optional<ReleaseRecord> record =
        new ReleaseService(repository, "query").current(artifactId, environment);
    return record.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
  }

  /**
   * 查询发布历史。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @return 记录列表，最新在前
   */
  @GetMapping
  public ResponseEntity<List<ReleaseRecord>> history(
      @RequestParam String artifactId, @RequestParam ReleaseEnvironment environment) {
    return ResponseEntity.ok(new ReleaseService(repository, "query").history(artifactId, environment));
  }

  /**
   * 回滚到上一生效版本。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @param servletRequest 当前请求（取操作者）
   * @return 回滚记录
   */
  @PostMapping("/rollback")
  public ResponseEntity<ReleaseRecord> rollback(
      @RequestParam String artifactId,
      @RequestParam ReleaseEnvironment environment,
      HttpServletRequest servletRequest) {
    return ResponseEntity.ok(service(servletRequest).rollback(artifactId, environment));
  }

  /**
   * 查询灰度路由结果（只读，不写发布记录）。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @param subjectKey 主体标识（参与确定性分桶）
   * @param servletRequest 当前请求（取会话租户，忽略客户端自报租户）
   * @return 路由结果（含桶值与灰度/稳定版本，可复现）
   */
  @GetMapping("/routing")
  public ResponseEntity<CanaryRouting> routing(
      @RequestParam String artifactId,
      @RequestParam ReleaseEnvironment environment,
      @RequestParam String subjectKey,
      HttpServletRequest servletRequest) {
    Object tenant = servletRequest.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    String tenantId = tenant == null ? "" : tenant.toString();
    return ResponseEntity.ok(
        new CanaryRouter(new ReleaseService(repository, "query"))
            .route(artifactId, environment, tenantId, subjectKey));
  }

  /**
   * 灰度晋升：把当前生效版本灰度比例单调提升到目标值（追加发布记录，带审计）。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @param targetPercent 目标百分比（须大于当前值且 ≤100）
   * @param servletRequest 当前请求（取操作者）
   * @return 新的生效发布记录
   */
  @PostMapping("/promote")
  public ResponseEntity<ReleaseRecord> promote(
      @RequestParam String artifactId,
      @RequestParam ReleaseEnvironment environment,
      @RequestParam int targetPercent,
      HttpServletRequest servletRequest) {
    return ResponseEntity.ok(
        new CanaryPromotionService(service(servletRequest))
            .promote(artifactId, environment, targetPercent));
  }

  private ReleaseService service(HttpServletRequest request) {
    Object operator = request.getAttribute(SessionTenantFilter.OPERATOR_ATTRIBUTE);
    return new ReleaseService(
        repository, operator == null ? "anonymous" : operator.toString(), auditRecorder);
  }
}
