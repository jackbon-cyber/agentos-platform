// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\fde\IntegrationHubService.java
package com.example.border.agentos.app.fde;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 企业连接器登记与真实连通性探测。
 *
 * <p>凭据只存 credentialRef 引用名；疑似明文密钥（含 password=/secret= 键值或高熵长串）拒绝入库。
 * 探测必须真实发 HTTP 请求：未发请求不得返回成功。
 */
public class IntegrationHubService {

  private static final Duration PROBE_TIMEOUT = Duration.ofSeconds(3);
  private static final int SECRET_LENGTH_THRESHOLD = 32;
  private static final double ENTROPY_THRESHOLD = 3.5;

  private final Map<String, Map<String, Connector>> connectorsByTenant =
      new ConcurrentHashMap<>(16);
  private final HttpClient httpClient;

  public IntegrationHubService() {
    // 连通性探测必须直连目标：开发机/CI 注入的系统代理会让本地/内网目标误报超时；
    // 需要代理的部署应显式配置，此处不默默继承环境代理。
    this(HttpClient.newBuilder()
        .connectTimeout(PROBE_TIMEOUT)
        .proxy(java.net.ProxySelector.of(null))
        .build());
  }

  IntegrationHubService(HttpClient httpClient) {
    this.httpClient = httpClient;
  }

  /** 连接器登记。 */
  public record Connector(String connectorId, String kind, String baseUri, String credentialRef) {}

  /** 连通性探测结果；不可达时 reachable=false 且 error 非空，不假成功。 */
  public record ProbeResult(String connectorId, boolean reachable, Integer statusCode, String error) {}

  /** 登记连接器；同租户同 ID 重复登记冲突 409。 */
  public Connector register(String tenantId, Connector connector) {
    validate(connector);
    String t = tenantId == null ? "" : tenantId;
    Map<String, Connector> connectors =
        connectorsByTenant.computeIfAbsent(t, k -> new ConcurrentHashMap<>(16));
    if (connectors.putIfAbsent(connector.connectorId(), connector) != null) {
      throw new BridgeException(
          AgentOsErrorCode.CONNECTOR_CONFLICT, "连接器已存在: " + connector.connectorId());
    }
    return connector;
  }

  private void validate(Connector c) {
    if (c == null || isBlank(c.connectorId())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "connectorId 不能为空");
    }
    if (isBlank(c.kind())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "kind 不能为空");
    }
    if (isBlank(c.baseUri())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "baseUri 不能为空");
    }
    URI uri;
    try {
      uri = URI.create(c.baseUri());
    } catch (IllegalArgumentException e) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "baseUri 非法: " + c.baseUri());
    }
    if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "baseUri 必须为 http/https");
    }
    if (isBlank(c.credentialRef())) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "credentialRef 不能为空");
    }
    if (looksLikePlaintextSecret(c.credentialRef())) {
      throw new BridgeException(
          AgentOsErrorCode.INVALID_REQUEST, "credentialRef 疑似明文密钥，拒绝入库；请只存引用名");
    }
  }

  static boolean looksLikePlaintextSecret(String ref) {
    String lower = ref.toLowerCase();
    if (lower.contains("password=") || lower.contains("secret=") || lower.contains("passwd=")) {
      return true;
    }
    String trimmed = ref.trim();
    if (trimmed.length() >= SECRET_LENGTH_THRESHOLD
        && trimmed.chars().allMatch(ch -> Character.isLetterOrDigit(ch) || ch == '-' || ch == '_'
            || ch == '+' || ch == '/' || ch == '=' || ch == '.')) {
      return shannonEntropy(trimmed) > ENTROPY_THRESHOLD;
    }
    return false;
  }

  private static double shannonEntropy(String value) {
    Map<Character, Integer> counts = new HashMap<>(16);
    for (char ch : value.toCharArray()) {
      counts.merge(ch, 1, Integer::sum);
    }
    double entropy = 0.0;
    for (int count : counts.values()) {
      double p = (double) count / value.length();
      entropy -= p * (Math.log(p) / Math.log(2));
    }
    return entropy;
  }

  /** 列出本租户连接器。 */
  public List<Connector> list(String tenantId) {
    return new ArrayList<>(
        connectorsByTenant.getOrDefault(tenantId == null ? "" : tenantId, Map.of()).values());
  }

  /** 注销连接器；不存在（含跨租户）统一 404。 */
  public void delete(String tenantId, String connectorId) {
    Map<String, Connector> connectors =
        connectorsByTenant.getOrDefault(tenantId == null ? "" : tenantId, Map.of());
    if (connectorId == null || connectors.remove(connectorId) == null) {
      throw new BridgeException(AgentOsErrorCode.CONNECTOR_NOT_FOUND, "连接器不存在: " + connectorId);
    }
  }

  /** 真实 HTTP 探测已登记地址。 */
  public ProbeResult probe(String tenantId, String connectorId) {
    Connector connector =
        connectorsByTenant.getOrDefault(tenantId == null ? "" : tenantId, Map.of()).get(connectorId);
    if (connector == null) {
      throw new BridgeException(AgentOsErrorCode.CONNECTOR_NOT_FOUND, "连接器不存在: " + connectorId);
    }
    try {
      HttpRequest request = HttpRequest.newBuilder(URI.create(connector.baseUri()))
          .timeout(PROBE_TIMEOUT)
          .GET()
          .build();
      HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
      return new ProbeResult(connectorId, true, response.statusCode(), null);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return new ProbeResult(connectorId, false, null, "探测被中断: " + e.getMessage());
    } catch (Exception e) {
      return new ProbeResult(connectorId, false, null, "连接失败: " + e.getMessage());
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
