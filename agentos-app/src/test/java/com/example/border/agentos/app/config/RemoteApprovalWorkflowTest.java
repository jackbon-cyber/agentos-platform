// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\config\RemoteApprovalWorkflowTest.java
package com.example.border.agentos.app.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 远程审批适配的 HTTP 契约测试。
 *
 * <p>为什么用真实 HTTP Server：这是跨仓边界，协议形状、鉴权头与失败语义
 * 必须与 data-agent 的 /api/platform/approvals 对齐，Mock 无法验证序列化。
 */
class RemoteApprovalWorkflowTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String TOKEN = "agentos-token";

  private HttpServer server;
  private RemoteApprovalWorkflow workflow;
  private final List<Map<String, Object>> requests = new ArrayList<>();
  private boolean rejectNextSubmit = false;

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(0), 0);
    server.createContext("/api/platform/approvals", exchange -> {
      String auth = exchange.getRequestHeaders().getFirst("Authorization");
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      Map<String, Object> parsed = body.isBlank()
          ? Map.of() : MAPPER.readValue(body, Map.class);
      Map<String, Object> record = new LinkedHashMap<>(parsed);
      record.put("auth", auth);
      requests.add(record);
      if (!TOKEN.equals(auth.substring(7))) {
        respond(exchange, 401, Map.of("error", "未授权"));
        return;
      }
      if ("GET".equals(exchange.getRequestMethod())) {
        respond(exchange, 200, Map.of(
            "records", List.of(Map.of(
                "key", "agentos:high_risk:gate",
                "status", "APPROVED"))));
        return;
      }
      if (rejectNextSubmit) {
        rejectNextSubmit = false;
        respond(exchange, 503, Map.of("error", "远端不可用"));
        return;
      }
      respond(exchange, 200, Map.of(
          "key", "agentos:high_risk:gate",
          "status", "PENDING",
          "idempotent", true));
    });
    server.createContext("/api/platform/approvals/decision", exchange -> {
      String auth = exchange.getRequestHeaders().getFirst("Authorization");
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      Map<String, Object> parsed = body.isBlank()
          ? Map.of() : MAPPER.readValue(body, Map.class);
      Map<String, Object> record = new LinkedHashMap<>(parsed);
      record.put("auth", auth);
      requests.add(record);
      respond(exchange, 200, Map.of(
          "key", "agentos:high_risk:gate",
          "status", "APPROVE".equals(parsed.get("action")) ? "APPROVED" : "REJECTED"));
    });
    server.start();
    workflow = new RemoteApprovalWorkflow(
        URI.create("http://localhost:" + server.getAddress().getPort()),
        TOKEN, "agentos", "gate", Duration.ofSeconds(5));
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, Object body)
      throws IOException {
    byte[] bytes = MAPPER.writeValueAsBytes(body);
    exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(status, bytes.length);
    try (var out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  @Test
  void createApproveAndRejectSynchronizeWithRemoteLedger() {
    String ticket = workflow.create("high_risk");
    assertThat(ticket).isEqualTo(RemoteApprovalWorkflow.TICKET_PREFIX + "high_risk");
    assertThat(requests.get(0)).containsEntry("outcomeId", "high_risk")
        .containsEntry("category", "gate")
        .containsEntry("auth", "Bearer " + TOKEN);
    assertThat(workflow.pending()).containsExactly(ticket);

    workflow.approve(ticket, "alice");
    assertThat(requests.get(1)).containsEntry("action", "approve")
        .containsEntry("reviewer", "alice");
    assertThat(workflow.pendingCount()).isZero();

    String second = workflow.create("high_risk");
    workflow.reject(second, "bob", "风险误判");
    assertThat(requests.get(3)).containsEntry("action", "reject")
        .containsEntry("reason", "风险误判");
  }

  @Test
  void isApprovedRestoresFromRemoteAfterLocalCacheLoss() {
    String ticket = workflow.create("high_risk");
    RemoteApprovalWorkflow fresh = new RemoteApprovalWorkflow(
        URI.create("http://localhost:" + server.getAddress().getPort()),
        TOKEN, "agentos", "gate", Duration.ofSeconds(5));
    assertThatThrownBy(() -> fresh.isApproved(ticket))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(workflow.isApproved(ticket)).isTrue();
  }

  @Test
  void remoteOutageFailsClosedInsteadOfGrantingApproval() {
    rejectNextSubmit = true;
    assertThatThrownBy(() -> workflow.create("high_risk"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("503");
    assertThat(workflow.pending()).isEmpty();
  }

  @Test
  void invalidConfigurationIsRejected() {
    assertThatThrownBy(() -> new RemoteApprovalWorkflow(
        URI.create("http://localhost:8080"), "", "agentos", "gate", Duration.ofSeconds(5)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
