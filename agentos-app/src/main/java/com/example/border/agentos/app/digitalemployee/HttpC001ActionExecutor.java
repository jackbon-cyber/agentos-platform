// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\HttpC001ActionExecutor.java
package com.example.border.agentos.app.digitalemployee;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;

/**
 * 通过 ontology-platform 客户 VIP 域端点执行资格判定与 ChangeLevel。
 *
 * <p>为什么由组合根发签名令牌：双轨鉴权下 ontology-platform 生产路径要求
 * 签名令牌，凭据由部署环境注入，绝不从客户端请求透传。
 */
public final class HttpC001ActionExecutor implements C001ActionExecutor {

  /** 令牌请求头。 */
  private static final String TOKEN_HEADER = "X-Auth-Token";

  private final RestTemplate rest;
  private final String baseUri;
  private final String signingKey;
  private final String actor;
  private final String role;

  /**
   * 构造执行器。
   *
   * @param rest REST 客户端
   * @param baseUri ontology-platform 基础地址
   * @param signingKey 签名密钥
   * @param actor 主体
   * @param role 角色
   */
  public HttpC001ActionExecutor(
      RestTemplate rest, String baseUri, String signingKey, String actor, String role) {
    if (signingKey == null || signingKey.isBlank()) {
      throw new IllegalArgumentException("Ontology 桥接签名密钥不能为空");
    }
    this.rest = rest;
    this.baseUri = baseUri.endsWith("/") ? baseUri.substring(0, baseUri.length() - 1) : baseUri;
    this.signingKey = signingKey;
    this.actor = actor;
    this.role = role;
  }

  @Override
  public Map<String, Object> assessEligibility(
      String tenantId, Map<String, Object> customerAttributes) {
    Map<String, Object> body = new LinkedHashMap<>(customerAttributes);
    body.put("tenant_id", tenantId);
    return post("/api/customer-vip/eligibility", tenantId, body);
  }

  @Override
  public Map<String, Object> executeChangeLevel(
      String tenantId, String customerCode, String idempotencyKey,
      boolean approvalRequired, boolean approvalGranted) {
    return executeChangeLevel(tenantId, customerCode, idempotencyKey,
        approvalRequired, approvalGranted, false);
  }

  @Override
  public Map<String, Object> executeChangeLevel(
      String tenantId, String customerCode, String idempotencyKey,
      boolean approvalRequired, boolean approvalGranted, boolean simulateCrmDesync) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("tenant_id", tenantId);
    body.put("action_id", "ChangeLevel");
    body.put("customer_code", customerCode);
    body.put("target_level", DigitalEmployeeRuntime.VIP_LEVEL);
    body.put("idempotency_key", idempotencyKey);
    body.put("approval_required", approvalRequired);
    body.put("approval_granted", approvalGranted);
    body.put("simulate_crm_desync", simulateCrmDesync);
    return post("/api/customer-vip/change-level", tenantId, body);
  }

  @Override
  public Optional<String> readCrmSyncedLevel(String tenantId, String customerCode) {
    Map<String, Object> body = rest.exchange(
        baseUri + "/api/customer-vip/crm-state?customerCode=" + java.net.URLEncoder.encode(customerCode, java.nio.charset.StandardCharsets.UTF_8),
        org.springframework.http.HttpMethod.GET,
        new HttpEntity<>(headers(tenantId)), new ParameterizedTypeReference<Map<String, Object>>() {})
        .getBody();
    if (body == null || !Boolean.TRUE.equals(body.get("present"))) {
      return Optional.empty();
    }
    String level = String.valueOf(body.getOrDefault("syncedLevel", ""));
    return level.isBlank() ? Optional.empty() : Optional.of(level);
  }

  private HttpHeaders headers(String tenantId) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set(TOKEN_HEADER, signToken(tenantId));
    return headers;
  }

  private Map<String, Object> post(String path, String tenantId, Map<String, Object> body) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set(TOKEN_HEADER, signToken(tenantId));
    return rest.exchange(baseUri + path, HttpMethod.POST,
        new HttpEntity<>(body, headers), new ParameterizedTypeReference<Map<String, Object>>() {})
        .getBody();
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
      throw new IllegalStateException("Ontology 桥接令牌签名失败", exception);
    }
  }
}
