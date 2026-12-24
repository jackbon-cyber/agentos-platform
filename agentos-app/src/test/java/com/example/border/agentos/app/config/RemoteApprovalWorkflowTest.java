// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\config\RemoteApprovalWorkflowTest.java
package com.example.border.agentos.app.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
 * <p>为什么用真实 HTTP Server 且维护有状态账本：这是跨仓边界，协议形状、鉴权头与
 * 失败语义必须与 data-agent 的 /api/platform/approvals 对齐；有状态替身还能验证
 * 「进程重启后从远端重建」这一新行为，固定返回 APPROVED 的替身会掩盖待审语义。
 */
class RemoteApprovalWorkflowTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String TOKEN = "agentos-token";
  private static final String TENANT = "agentos";
  private static final String CATEGORY = "gate";

  private HttpServer server;
  private RemoteApprovalWorkflow workflow;
  private final List<Map<String, Object>> requests = new ArrayList<>();
  private final Map<String, Map<String, Object>> ledger = new LinkedHashMap<>();
  private boolean outage = false;

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(0), 0);
    server.createContext("/api/platform/approvals/decision", exchange -> {
      Map<String, Object> parsed = readBody(exchange);
      if (outage) {
        respond(exchange, 503, Map.of("error", "远端不可用"));
        return;
      }
      String key = TENANT + ":" + parsed.get("outcomeId") + ":" + parsed.get("category");
      Map<String, Object> record = ledger.get(key);
      if (record == null) {
        respond(exchange, 404, Map.of("error", "补丁不存在"));
        return;
      }
      String status = "approve".equals(parsed.get("action")) ? "APPROVED" : "REJECTED";
      record.put("status", status);
      if (parsed.get("reviewer") != null) {
        record.put("reviewer", parsed.get("reviewer"));
      }
      if (parsed.get("reason") != null) {
        record.put("reason", parsed.get("reason"));
      }
      respond(exchange, 200, Map.of("key", key, "status", status, "effective", "APPROVED".equals(status)));
    });
    server.createContext("/api/platform/approvals", exchange -> {
      Map<String, Object> parsed = readBody(exchange);
      if (!TOKEN.equals(exchange.getRequestHeaders().getFirst("Authorization").substring(7))) {
        respond(exchange, 401, Map.of("error", "未授权"));
        return;
      }
      if ("GET".equals(exchange.getRequestMethod())) {
        if (outage) {
          respond(exchange, 503, Map.of("error", "远端不可用"));
          return;
        }
        respond(exchange, 200, Map.of("tenant", TENANT, "records", new ArrayList<>(ledger.values())));
        return;
      }
      if (outage) {
        respond(exchange, 503, Map.of("error", "远端不可用"));
        return;
      }
      String key = TENANT + ":" + parsed.get("outcomeId") + ":" + parsed.get("category");
      Map<String, Object> record = ledger.computeIfAbsent(key, k -> {
        Map<String, Object> created = new LinkedHashMap<>();
        created.put("key", k);
        created.put("status", "PENDING");
        created.put("description", parsed.getOrDefault("description", ""));
        created.put("reviewer", "");
        created.put("reason", "");
        created.put("history", List.of("PENDING"));
        return created;
      });
      respond(exchange, 200, Map.of("key", key, "status", record.get("status"), "idempotent", true));
    });
    server.start();
    workflow = new RemoteApprovalWorkflow(
        URI.create("http://localhost:" + server.getAddress().getPort()),
        TOKEN, TENANT, CATEGORY, Duration.ofSeconds(5));
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  private Map<String, Object> readBody(com.sun.net.httpserver.HttpExchange exchange) throws IOException {
    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    @SuppressWarnings("unchecked")
    Map<String, Object> parsed = body.isBlank() ? Map.of() : MAPPER.readValue(body, Map.class);
    Map<String, Object> record = new LinkedHashMap<>(parsed);
    record.put("auth", exchange.getRequestHeaders().getFirst("Authorization"));
    requests.add(record);
    return parsed;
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

  private RemoteApprovalWorkflow fresh() {
    return new RemoteApprovalWorkflow(
        URI.create("http://localhost:" + server.getAddress().getPort()),
        TOKEN, TENANT, CATEGORY, Duration.ofSeconds(5));
  }

  @Test
  void createApproveAndRejectSynchronizeWithRemoteLedger() {
    String ticket = workflow.create("high_risk");
    assertThat(ticket).isEqualTo(RemoteApprovalWorkflow.TICKET_PREFIX + "high_risk");
    assertThat(workflow.pending()).containsExactly(ticket);
    assertThat(workflow.isApproved(ticket)).isFalse();

    workflow.approve(ticket, "alice");
    assertThat(workflow.isApproved(ticket)).isTrue();
    assertThat(workflow.pending()).isEmpty();

    workflow.create("other_risk");
    String rejected = RemoteApprovalWorkflow.TICKET_PREFIX + "other_risk";
    workflow.reject(rejected, "bob", "风险误判");
    assertThat(workflow.isApproved(rejected)).isFalse();
    // 已拒绝的单不得重新出现在待审列表，否则会被重复审批。
    assertThat(workflow.pending()).isEmpty();
    assertThat(workflow.ticket(rejected).reason()).isEqualTo("风险误判");
  }

  @Test
  void isApprovedRestoresFromRemoteAfterLocalCacheLoss() {
    String ticket = workflow.create("high_risk");
    workflow.approve(ticket, "alice");

    // 新进程本地无缓存：应从远端账本重建而不是抛「审批单不存在」。
    assertThat(fresh().isApproved(ticket)).isTrue();
    assertThat(fresh().ticket(ticket).approver()).isEqualTo("alice");
  }

  @Test
  void pendingIncludesTicketsCreatedBeforeRestart() {
    String ticket = workflow.create("high_risk");
    assertThat(fresh().pending()).containsExactly(ticket);
    assertThat(fresh().pendingCount()).isEqualTo(1);
  }

  @Test
  void remoteOutageFailsClosedInsteadOfGrantingApproval() {
    outage = true;
    assertThatThrownBy(() -> workflow.create("high_risk"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("503");
    // 查询路径同样 fail-closed：不得把「查不到」误报为已批准或空待审。
    assertThatThrownBy(() -> workflow.pending())
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> workflow.isApproved(RemoteApprovalWorkflow.TICKET_PREFIX + "high_risk"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void unknownTicketIsRejectedAfterRemoteSync() {
    assertThatThrownBy(() -> workflow.isApproved(RemoteApprovalWorkflow.TICKET_PREFIX + "missing"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("审批单不存在");
  }

  @Test
  void invalidConfigurationIsRejected() {
    assertThatThrownBy(() -> new RemoteApprovalWorkflow(
        URI.create("http://localhost:8080"), "", TENANT, CATEGORY, Duration.ofSeconds(5)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
