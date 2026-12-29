package com.example.border.agentos.app.config;

import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * FDE 控制面到语义后端的 HTTP 网关。
 *
 * <p>为什么独立成端口：控制面只负责身份推导、租户覆盖与失败映射，
 * 业务语义全部留在语义后端；任何本地「成功」兜底都会伪造执行结果，
 * 因此不可用、非 2xx 与非法响应一律 fail-closed。
 */
public final class OntologyHttpGateway {

  /** 后端签名令牌请求头。 */
  public static final String BACKEND_TOKEN_HEADER = "X-Auth-Token";

  /** 默认连接与读取超时（毫秒）。 */
  private static final int DEFAULT_TIMEOUT_MILLIS = 5000;

  /** 已配置的控制面主体角色。 */
  private static final String CONTROL_PLANE_ROLE = "order_operator";

  private final RestTemplate restTemplate;
  private final String baseUri;
  private final String signingKey;
  private final String actor;

  /**
   * 构造网关。
   *
   * @param baseUri 语义后端基址，如 {@code http://127.0.0.1:8081}
   * @param signingKey 与语义后端共享的 HMAC 签名密钥
   * @param actor 控制面签发令牌使用的主体标识
   * @param timeoutMillis HTTP 超时（毫秒）
   */
  public OntologyHttpGateway(
      String baseUri, String signingKey, String actor, int timeoutMillis) {
    if (baseUri == null || baseUri.isBlank()) {
      throw new IllegalArgumentException("语义后端地址未配置");
    }
    if (signingKey == null || signingKey.isBlank()) {
      throw new IllegalArgumentException("语义后端签名密钥未配置");
    }
    if (actor == null || actor.isBlank()) {
      throw new IllegalArgumentException("控制面主体标识未配置");
    }
    this.baseUri = baseUri.replaceAll("/$", "");
    this.signingKey = signingKey;
    this.actor = actor;
    this.restTemplate = new RestTemplate();
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofMillis(timeoutMillis));
    factory.setReadTimeout(Duration.ofMillis(timeoutMillis));
    this.restTemplate.setRequestFactory(factory);
  }

  /** 默认超时网关（便于测试注入固定超时）。 */
  public OntologyHttpGateway(String baseUri, String signingKey, String actor) {
    this(baseUri, signingKey, actor, DEFAULT_TIMEOUT_MILLIS);
  }

  /**
   * 调用语义后端上下文端点。
   *
   * @param tenant 已解析租户
   * @param task 业务任务描述
   * @return 后端返回的上下文对象
   * @throws IllegalStateException 后端不可达、拒绝或响应非法
   */
  public Map<String, Object> buildContext(String tenant, String task) {
    return exchange(HttpMethod.POST, "/api/context/build",
        Map.of("tenant", tenant, "task", task,
            "workspace_id", "ws-a", "model_version", "ontology-v3"), tenant);
  }

  /**
   * 调用语义后端动作执行端点，透传已验证主体与幂等键。
   *
   * @param tenant 已解析租户
   * @param body 动作请求体（action_id、idempotency_key 及业务参数）
   * @return 后端返回的真实执行与回读结果
   * @throws IllegalStateException 后端不可达、拒绝或响应非法
   */
  public Map<String, Object> executeAction(String tenant, Map<String, Object> body) {
    Map<String, Object> payload = new java.util.LinkedHashMap<>(body);
    payload.put("tenant", tenant);
    return exchange(HttpMethod.POST, "/api/actions/execute", payload, tenant);
  }

  /** 统一 HTTP 调用与失败映射，禁止任何本地占位成功。 */
  @SuppressWarnings("unchecked")
  private Map<String, Object> exchange(
      HttpMethod method, String path, Object body, String tenant) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set(BACKEND_TOKEN_HEADER, issueToken(tenant));
    try {
      ResponseEntity<Map> response = restTemplate.exchange(
          baseUri + path, method, new HttpEntity<>(body, headers), Map.class);
      if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
        throw new IllegalStateException(
            "语义后端返回异常状态: " + response.getStatusCode());
      }
      return response.getBody();
    } catch (ResourceAccessException exception) {
      throw new IllegalStateException("语义后端不可达或超时: " + path, exception);
    } catch (HttpClientErrorException | HttpServerErrorException exception) {
      throw new IllegalStateException(
          "语义后端拒绝请求: status=" + exception.getStatusCode()
              + ", body=" + exception.getResponseBodyAsString(), exception);
    } catch (RestClientException exception) {
      throw new IllegalStateException("语义后端响应无法解析: " + path, exception);
    }
  }

  /** 为当前已验证租户与主体签发短时 HMAC 令牌。 */
  private String issueToken(String tenant) {
    try {
      String payload = actor + "." + CONTROL_PLANE_ROLE + "." + tenant;
      javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
      mac.init(new javax.crypto.spec.SecretKeySpec(
          signingKey.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
      String signature = java.util.HexFormat.of().formatHex(
          mac.doFinal(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
      return payload + "." + signature;
    } catch (java.security.NoSuchAlgorithmException | java.security.InvalidKeyException exception) {
      throw new IllegalStateException("无法签发语义后端身份令牌", exception);
    }
  }
}
