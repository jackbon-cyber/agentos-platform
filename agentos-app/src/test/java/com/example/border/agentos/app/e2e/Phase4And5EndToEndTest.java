// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\Phase4And5EndToEndTest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * 阶段4/5 后端端到端测试：真实 HTTP + 真实 PostgreSQL。
 *
 * <p>编排链：登记版本 → 发布灰度 → 路由只读查询 → 评估运行 → 现场画像/遥测 → 连接器登记与真实探测。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Phase4And5EndToEndTest {

  private static final String SESSION_TOKEN = "phase45-e2e-" + UUID.randomUUID();

  @LocalServerPort private int port;

  @Autowired private TestRestTemplate restTemplate;
  @Autowired private SsoService ssoService;
  @Autowired private SessionStore sessionStore;
  @Autowired private TenantRegistry tenantRegistry;

  private String artifactId;

  @BeforeEach
  void login() {
    artifactId = "e2e-art-" + UUID.randomUUID();
    Session session = ssoService.login("demo-user", SESSION_TOKEN);
    sessionStore.save(new LoginSession(
        session.token(), session.userId(), session.workspaceId(), session.role(),
        session.provider(), tenantRegistry.tenantOfWorkspace(session.workspaceId()).value(),
        session.expiresAt()));
  }

  private HttpHeaders headers() {
    HttpHeaders h = new HttpHeaders();
    h.setContentType(MediaType.APPLICATION_JSON);
    h.set(SessionTenantFilter.SESSION_HEADER, SESSION_TOKEN);
    return h;
  }

  private ResponseEntity<Map> post(String url, Object body) {
    return restTemplate.postForEntity(url, new HttpEntity<>(body, headers()), Map.class);
  }

  private ResponseEntity<Map> get(String url) {
    return restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers()), Map.class);
  }

  @Test
  @DisplayName("灰度发布→路由只读→评估→遥测→连接器探测 编排全通")
  void phase45Orchestration() {
    // 登记 V1/V2
    assertThat(post("/api/agentos/releases/versions", Map.of(
        "artifactId", artifactId, "artifactKind", "ONTOLOGY", "version", "V1",
        "contentRef", "ref/V1", "description", "d")).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(post("/api/agentos/releases/versions", Map.of(
        "artifactId", artifactId, "artifactKind", "ONTOLOGY", "version", "V2",
        "contentRef", "ref/V2", "description", "d")).getStatusCode()).isEqualTo(HttpStatus.OK);

    // 发布 V1 全量，再发布 V2 灰度 50%
    assertThat(post("/api/agentos/releases", Map.of(
        "artifactId", artifactId, "version", "V1", "environment", "PRODUCTION",
        "canaryPercent", 100)).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(post("/api/agentos/releases", Map.of(
        "artifactId", artifactId, "version", "V2", "environment", "PRODUCTION",
        "canaryPercent", 50)).getStatusCode()).isEqualTo(HttpStatus.OK);

    // 路由查询只读：两次一致、历史条数不变
    String routingUrl = "/api/agentos/releases/routing?artifactId=" + artifactId
        + "&environment=PRODUCTION&subjectKey=user-1";
    ResponseEntity<Map> r1 = get(routingUrl);
    ResponseEntity<Map> r2 = get(routingUrl);
    assertThat(r1.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(r1.getBody()).containsEntry("canaryVersion", "V2").containsEntry("stableVersion", "V1");
    assertThat(r1.getBody()).containsEntry("bucket", r2.getBody().get("bucket"));
    assertThat(r1.getBody()).containsEntry("routedVersion", r2.getBody().get("routedVersion"));

    ResponseEntity<List> history = restTemplate.exchange(
        "/api/agentos/releases?artifactId=" + artifactId + "&environment=PRODUCTION",
        HttpMethod.GET, new HttpEntity<>(headers()), List.class);
    assertThat(history.getBody()).hasSize(2);

    // 空主体 400（发送空参数值；%20 会被 RestTemplate 二次编码为字面量，测不到空白校验）
    assertThat(get("/api/agentos/releases/routing?artifactId=" + artifactId
        + "&environment=PRODUCTION&subjectKey=").getStatusCode())
        .isEqualTo(HttpStatus.BAD_REQUEST);

    // Evaluation Lab：真实桥接产出（关键词留空=产出即通过）
    ResponseEntity<Map> eval = post("/api/agentos/eval-lab/runs", Map.of("samples", List.of(
        Map.of("sampleId", "s1", "workspaceId", "ws-a", "task", "查询高风险客户订单",
            "parameters", Map.of()))));
    assertThat(eval.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(eval.getBody()).containsEntry("total", 1).containsEntry("storageMode", "in-memory");
    String runId = (String) eval.getBody().get("runId");
    assertThat(get("/api/agentos/eval-lab/runs/" + runId).getStatusCode()).isEqualTo(HttpStatus.OK);

    // 空样本拒绝
    assertThat(post("/api/agentos/eval-lab/runs", Map.of("samples", List.of())).getStatusCode())
        .isEqualTo(HttpStatus.BAD_REQUEST);

    // FDE 现场画像 + 遥测
    assertThat(post("/api/agentos/fde/site-profile", Map.of(
        "siteId", "site-e2e", "customerName", "客户E2E", "environment", "PRODUCTION",
        "industry", "制造", "notes", "v1")).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(post("/api/agentos/fde/telemetry", Map.of(
        "eventType", "RUN_SUCCEEDED", "target", artifactId, "detail", "e2e-ok"))
        .getStatusCode()).isEqualTo(HttpStatus.OK);
    ResponseEntity<List> telemetry = restTemplate.exchange(
        "/api/agentos/fde/telemetry?eventType=RUN_SUCCEEDED",
        HttpMethod.GET, new HttpEntity<>(headers()), List.class);
    assertThat(telemetry.getBody()).isNotEmpty();

    // Integration Hub：明文拒绝 + 登记 + 真实探测本服务健康端点
    assertThat(post("/api/agentos/integrations/connectors", Map.of(
        "connectorId", "bad-1", "kind", "REST",
        "baseUri", "http://127.0.0.1:" + port + "/api/agentos/health",
        "credentialRef", "password=hunter2")).getStatusCode())
        .isEqualTo(HttpStatus.BAD_REQUEST);

    String connectorId = "conn-" + UUID.randomUUID();
    assertThat(post("/api/agentos/integrations/connectors", Map.of(
        "connectorId", connectorId, "kind", "REST",
        "baseUri", "http://127.0.0.1:" + port + "/api/agentos/health",
        "credentialRef", "vault-ref/customer-order")).getStatusCode()).isEqualTo(HttpStatus.OK);

    ResponseEntity<Map> probe = post("/api/agentos/integrations/connectors/" + connectorId + "/probe", Map.of());
    assertThat(probe.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(probe.getBody()).containsEntry("reachable", true).containsEntry("statusCode", 200);
  }

  @Test
  @DisplayName("未发布制品路由返回 404 语义错误")
  void routingNeverReleased404() {
    ResponseEntity<Map> resp = get("/api/agentos/releases/routing?artifactId=never-" + UUID.randomUUID()
        + "&environment=PRODUCTION&subjectKey=user-1");
    assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(resp.getBody()).containsEntry("code", "RELEASE_VERSION_NOT_FOUND");
  }
}
