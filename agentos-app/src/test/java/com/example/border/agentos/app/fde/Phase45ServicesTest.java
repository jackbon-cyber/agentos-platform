// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\fde\Phase45ServicesTest.java
package com.example.border.agentos.app.fde;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** 阶段4/5 服务单元测试：评估打分、现场遥测隔离、连接器登记与真实探测。 */
class Phase45ServicesTest {

  private HttpServer server;

  @AfterEach
  void stop() {
    if (server != null) {
      server.stop(0);
    }
  }

  private OntologyContextAdapter fakeAdapter() {
    OntologyContextAdapter adapter = Mockito.mock(OntologyContextAdapter.class);
    Mockito.when(adapter.build(Mockito.any(BridgeContextRequest.class)))
        .thenAnswer(invocation -> {
          BridgeContextRequest req = invocation.getArgument(0);
          if (req.task().contains("FAIL")) {
            throw new BridgeException(AgentOsErrorCode.UPSTREAM_FAILURE, "上游失败");
          }
          return new BridgeContextResponse(
              req.workspaceId(), "ontology-v3", "2026-12-30T00:00:00Z",
              List.of("retrieval"), List.of(new BridgeContextResponse.BridgeContextObject(
                  "C001", "Customer", Map.of("risk", "high"))),
              List.of("高风险客户需复核"), List.of());
        });
    return adapter;
  }

  @Test
  @DisplayName("评估：真实产出打分、单条失败不中断整批、空集拒绝、跨租户不可见")
  void evalLab() {
    EvalLabService service = new EvalLabService(fakeAdapter());
    EvalLabService.EvalRunRecord record = service.run("tenant-a", new EvalLabService.EvalRunRequest(List.of(
        new EvalLabService.EvalSample("s1", "ws-a", "查询高风险客户", "高风险", Map.of()),
        new EvalLabService.EvalSample("s2", "ws-a", "FAIL 任务", "x", Map.of()),
        new EvalLabService.EvalSample("s3", "ws-a", "查询客户", "不存在的词", Map.of()))));
    assertThat(record.total()).isEqualTo(3);
    assertThat(record.passed()).isEqualTo(1);
    assertThat(record.results()).extracting(r -> r.passed()).containsExactly(true, false, false);
    assertThat(record.results().get(1).errorCode()).isEqualTo("UPSTREAM_FAILURE");
    assertThat(service.get("tenant-a", record.runId())).isEqualTo(record);
    assertThatThrownBy(() -> service.get("tenant-b", record.runId()))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.RESOURCE_NOT_FOUND);
    assertThatThrownBy(() -> service.run("tenant-a", new EvalLabService.EvalRunRequest(List.of())))
        .isInstanceOf(BridgeException.class);
  }

  @Test
  @DisplayName("现场画像幂等更新与遥测只追加、跨租户隔离")
  void fde() {
    FdeService service = new FdeService();
    service.upsertSiteProfile("tenant-a", new FdeService.SiteProfile("site-1", "客户A", "PRODUCTION", "制造", "v1"));
    service.upsertSiteProfile("tenant-a", new FdeService.SiteProfile("site-1", "客户A", "PRODUCTION", "制造", "v2"));
    assertThat(service.getSiteProfile("tenant-a", "site-1").notes()).isEqualTo("v2");
    assertThatThrownBy(() -> service.getSiteProfile("tenant-b", "site-1"))
        .isInstanceOf(BridgeException.class);
    service.appendTelemetry("tenant-a", new FdeService.TelemetryEvent("RUN_FAILED", "agent-1", "boom", null));
    assertThat(service.listTelemetry("tenant-a", "RUN_FAILED")).hasSize(1);
    assertThat(service.listTelemetry("tenant-a", "RUN_FAILED").get(0).occurredAt()).isNotNull();
    assertThat(service.listTelemetry("tenant-b", null)).isEmpty();
    assertThatThrownBy(() -> service.appendTelemetry("tenant-a",
        new FdeService.TelemetryEvent("", "x", "y", null)))
        .isInstanceOf(BridgeException.class);
  }

  @Test
  @DisplayName("连接器：明文密钥拒绝、重复冲突、真实 HTTP 探测成功与不可达如实失败")
  void integration() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/health", ex -> {
      byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    server.start();
    String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/health";

    IntegrationHubService service = new IntegrationHubService();
    assertThatThrownBy(() -> service.register("tenant-a",
        new IntegrationHubService.Connector("c1", "REST", base, "password=hunter2")))
        .isInstanceOf(BridgeException.class);
    assertThatThrownBy(() -> service.register("tenant-a",
        new IntegrationHubService.Connector("c1", "REST", base, "aB3dE6gH9jK2mN5pQ8sT1vW4xY7zA0bC3dE6")))
        .isInstanceOf(BridgeException.class);

    service.register("tenant-a", new IntegrationHubService.Connector("c1", "REST", base, "vault-ref/customer-order"));
    assertThatThrownBy(() -> service.register("tenant-a",
        new IntegrationHubService.Connector("c1", "REST", base, "vault-ref/other")))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.CONNECTOR_CONFLICT);

    IntegrationHubService.ProbeResult ok = service.probe("tenant-a", "c1");
    assertThat(ok.reachable()).isTrue();
    assertThat(ok.statusCode()).isEqualTo(200);

    service.register("tenant-a", new IntegrationHubService.Connector(
        "dead", "REST", "http://127.0.0.1:1/nope", "vault-ref/dead"));
    IntegrationHubService.ProbeResult dead = service.probe("tenant-a", "dead");
    assertThat(dead.reachable()).isFalse();
    assertThat(dead.error()).isNotBlank();

    service.delete("tenant-a", "dead");
    assertThat(service.list("tenant-a")).extracting(c -> c.connectorId()).containsExactly("c1");
    assertThatThrownBy(() -> service.probe("tenant-b", "c1"))
        .isInstanceOf(BridgeException.class);
  }
}
