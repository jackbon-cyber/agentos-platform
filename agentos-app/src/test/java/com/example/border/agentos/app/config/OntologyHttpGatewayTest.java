// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\config\OntologyHttpGatewayTest.java
package com.example.border.agentos.app.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 控制面 HTTP 网关单元测试：happy path 与后端不可达失败路径。 */
class OntologyHttpGatewayTest {

  private static final String SIGNING_KEY = "test-only-signing-key-not-for-production";
  private static final String ACTOR = "fde-control-plane";

  private HttpServer server;
  private String capturedToken;

  @BeforeEach
  void startBackend() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/api/actions/execute", exchange -> {
      capturedToken = exchange.getRequestHeaders().getFirst(
          OntologyHttpGateway.BACKEND_TOKEN_HEADER);
      byte[] response = "{\"status\":\"SUCCEEDED\",\"verified\":true}"
          .getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, response.length);
      exchange.getResponseBody().write(response);
      exchange.close();
    });
    server.start();
  }

  @AfterEach
  void stopBackend() {
    server.stop(0);
  }

  @Test
  @DisplayName("happy path：透传已签名租户令牌并返回真实执行结果")
  void executesActionWithSignedTenantToken() {
    OntologyHttpGateway gateway = new OntologyHttpGateway(
        "http://127.0.0.1:" + server.getAddress().getPort(), SIGNING_KEY, ACTOR);

    Map<String, Object> result = gateway.executeAction(
        "tenant-a", Map.of("action_id", "resolveOrderException", "idempotency_key", "idem-1"));

    assertThat(result).containsEntry("status", "SUCCEEDED").containsEntry("verified", true);
    assertThat(capturedToken).startsWith(ACTOR + ".order_operator.tenant-a.");
  }

  @Test
  @DisplayName("失败路径：后端不可达时显式失败，不返回伪造成功")
  void failsClosedWhenBackendUnreachable() {
    OntologyHttpGateway gateway = new OntologyHttpGateway(
        "http://127.0.0.1:1", SIGNING_KEY, ACTOR, 500);

    assertThatThrownBy(() -> gateway.executeAction(
        "tenant-a", Map.of("action_id", "resolveOrderException")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("不可达");
  }
}
