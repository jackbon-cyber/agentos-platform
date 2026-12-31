// d:\myproject\agentos-platform\agentos-wiki-bridge\src\test\java\com\example\border\agentos\bridge\wiki\HttpWikiBridgeClientTest.java
package com.example.border.agentos.bridge.wiki;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

/** Wiki 桥 HMAC 签名与按需上下文加载测试。 */
class HttpWikiBridgeClientTest {

  @Test
  @DisplayName("按需上下文请求携带有效 HMAC 令牌并解析文档列表")
  void loadsTopicContextWithSignedToken() {
    RestTemplate rest = new RestTemplate();
    MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
    server.expect(request -> {
      assertThat(request.getMethod()).isEqualTo(HttpMethod.POST);
      assertThat(request.getURI().toString()).contains("/api/markdown-first/context?topic=vip-upgrade");
      String token = request.getHeaders().getFirst("X-Auth-Token");
      assertThat(token).startsWith("agentos-runtime.editor.tenant-a.");
      assertThat(token.split("\\.")).hasSize(4);
    }).andRespond(withSuccess("[{\"id\":\"vip-eligibility-rules\"}]", MediaType.APPLICATION_JSON));
    HttpWikiBridgeClient client = new HttpWikiBridgeClient(
        rest, "http://wiki-service:8081", "unit-test-key", "agentos-runtime", "editor");
    List<Map<String, Object>> result = client.loadTopicContext(
        "tenant-a", "vip-upgrade", List.of("doc-1"));
    assertThat(result).hasSize(1);
    assertThat(result.get(0)).containsEntry("id", "vip-eligibility-rules");
    server.verify();
  }

  @Test
  @DisplayName("缺少签名密钥时 fail-closed 拒绝构造")
  void rejectsMissingSigningKey() {
    assertThatThrownBy(() -> new HttpWikiBridgeClient(
        new RestTemplate(), "http://wiki-service:8081", "", "agentos-runtime", "editor"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
