// d:\myproject\agentos-platform\agentos-wiki-bridge\src\main\java\com\example\border\agentos\bridge\wiki\HttpWikiBridgeClient.java
package com.example.border.agentos.bridge.wiki;

import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

/**
 * 通过 HMAC 签名令牌访问 wiki-service 的 HTTP 桥接实现。
 *
 * <p>为什么沿用 wiki HMAC 而不是就地替换为 OIDC：既有 {@code /api/wiki/**}
 * 契约与生产路径 IT 依赖该签名格式；双轨并存是 ADR-0008 的硬约束。
 */
public final class HttpWikiBridgeClient implements WikiBridgeClient {

  /** 令牌请求头。 */
  private static final String TOKEN_HEADER = "X-Auth-Token";

  /** 默认写角色。 */
  private static final String DEFAULT_ROLE = "editor";

  private final RestTemplate rest;
  private final String baseUri;
  private final String signingKey;
  private final String actor;
  private final String role;

  /**
   * 构造 HTTP 桥接客户端。
   *
   * @param rest REST 客户端
   * @param baseUri wiki-service 基础地址
   * @param signingKey HMAC 签名密钥
   * @param actor 主体标识
   * @param role 角色
   */
  public HttpWikiBridgeClient(
      RestTemplate rest, String baseUri, String signingKey, String actor, String role) {
    if (signingKey == null || signingKey.isBlank()) {
      throw new IllegalArgumentException("Wiki 桥接签名密钥不能为空");
    }
    this.rest = rest;
    this.baseUri = baseUri.endsWith("/") ? baseUri.substring(0, baseUri.length() - 1) : baseUri;
    this.signingKey = signingKey;
    this.actor = actor;
    this.role = role == null || role.isBlank() ? DEFAULT_ROLE : role;
  }

  @Override
  public List<Map<String, Object>> loadTopicContext(
      String tenantId, String topic, List<String> documents) {
    String uri = baseUri + "/api/markdown-first/context?topic=" + encode(topic);
    ResponseEntity<List<Map<String, Object>>> response = rest.exchange(
        uri, HttpMethod.POST, new HttpEntity<>(Map.of("documents", documents), headers(tenantId)),
        new ParameterizedTypeReference<>() {});
    return response.getBody() == null ? List.of() : response.getBody();
  }

  @Override
  public List<Map<String, Object>> ingestBundle(String tenantId, List<String> documents) {
    ResponseEntity<List<Map<String, Object>>> response = rest.exchange(
        baseUri + "/api/markdown-first/bundles",
        HttpMethod.POST, new HttpEntity<>(Map.of("documents", documents), headers(tenantId)),
        new ParameterizedTypeReference<>() {});
    return response.getBody() == null ? List.of() : response.getBody();
  }

  @Override
  public Map<String, Object> lintDocuments(String tenantId, List<String> documents) {
    ResponseEntity<Map<String, Object>> response = rest.exchange(
        baseUri + "/api/markdown-first/lint",
        HttpMethod.POST, new HttpEntity<>(Map.of("documents", documents), headers(tenantId)),
        new ParameterizedTypeReference<>() {});
    return response.getBody() == null ? Map.of("passed", false, "findings", List.of()) : response.getBody();
  }

  private HttpHeaders headers(String tenantId) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set(TOKEN_HEADER, signToken(tenantId));
    return headers;
  }

  private String signToken(String tenantId) {
    String payload = actor + "." + role + "." + tenantId;
    try {
      javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
      mac.init(new javax.crypto.spec.SecretKeySpec(
          signingKey.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
      return payload + "." + java.util.HexFormat.of().formatHex(
          mac.doFinal(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (Exception exception) {
      throw new IllegalStateException("Wiki 桥接令牌签名失败", exception);
    }
  }

  private static String encode(String value) {
    return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
  }
}
