// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\JwksHttpKeySource.java
package com.example.border.agentos.app.security.oidc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * 从 IdP 的 JWKS 端点获取公钥，并按 TTL 缓存。
 *
 * <p>为什么缓存：每个请求都去访问 IdP 会让 IdP 成为单点，
 * 也让登录延迟取决于网络。缓存 TTL 可配置，以便密钥轮换后及时生效。
 *
 * <p>为什么遇到未知 kid 要强制刷新：密钥轮换时旧缓存必然 miss，
 * 若只在 TTL 到期后刷新，就会出现一段时间的登录失败。
 *
 * <p>为什么不支持对称算法（HS256）：共享密钥意味着每个验签方都能签发令牌，
 * 且与「公钥当 HMAC 密钥」的算法混淆攻击难以区分。
 */
public class JwksHttpKeySource implements JwksKeySource {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  /** 最短刷新间隔：防止伪造 kid 的请求把 IdP 打垮。 */
  private static final Duration MIN_REFRESH_INTERVAL = Duration.ofSeconds(10);

  private final URI jwksUri;
  private final Duration cacheTtl;
  private final HttpClient httpClient;
  private final Clock clock;

  private Map<String, PublicKey> cachedKeys = Map.of();
  private Instant cachedAt = Instant.EPOCH;

  /**
   * 构造公钥来源。
   *
   * @param jwksUri JWKS 地址
   * @param cacheTtl 缓存时间
   * @param clock 时钟（测试可固定）
   */
  public JwksHttpKeySource(URI jwksUri, Duration cacheTtl, Clock clock) {
    if (jwksUri == null || clock == null) {
      throw new IllegalArgumentException("JWKS 地址与时钟不能为空");
    }
    this.jwksUri = jwksUri;
    this.cacheTtl = cacheTtl == null ? OidcProperties.DEFAULT_JWKS_TTL : cacheTtl;
    this.clock = clock;
    this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  }

  @Override
  public synchronized PublicKey key(String keyId, String algorithm) {
    PublicKey cached = lookup(keyId);
    if (cached != null && !isStale()) {
      return cached;
    }
    if (!mayRefreshNow()) {
      // 刚刷新过仍找不到：不再刷新，直接失败，避免被伪造 kid 拖垮 IdP。
      throw new OidcException(
          OidcException.Reason.JWKS_UNAVAILABLE, "JWKS 中找不到 kid: " + keyId);
    }
    refresh();
    PublicKey refreshed = lookup(keyId);
    if (refreshed == null) {
      throw new OidcException(
          OidcException.Reason.JWKS_UNAVAILABLE, "JWKS 中找不到 kid: " + keyId);
    }
    return refreshed;
  }

  private PublicKey lookup(String keyId) {
    if (keyId != null && cachedKeys.containsKey(keyId)) {
      return cachedKeys.get(keyId);
    }
    // 只有一把密钥时允许忽略 kid：部分 IdP 不返回 kid。
    return cachedKeys.size() == 1 ? cachedKeys.values().iterator().next() : null;
  }

  private boolean isStale() {
    return !clock.instant().isBefore(cachedAt.plus(cacheTtl));
  }

  /** 距离上次刷新是否已超过最小间隔：防止伪造 kid 的请求把 IdP 打垮。 */
  private boolean mayRefreshNow() {
    return !clock.instant().isBefore(cachedAt.plus(MIN_REFRESH_INTERVAL));
  }

  private void refresh() {
    try {
      HttpRequest request = HttpRequest.newBuilder(jwksUri).timeout(Duration.ofSeconds(10)).GET().build();
      HttpResponse<String> response =
          httpClient.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) {
        throw new OidcException(
            OidcException.Reason.JWKS_UNAVAILABLE, "JWKS 响应状态: " + response.statusCode());
      }
      cachedKeys = parseKeys(response.body());
      cachedAt = clock.instant();
    } catch (OidcException exception) {
      throw exception;
    } catch (IOException | InterruptedException exception) {
      if (exception instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      throw new OidcException(
          OidcException.Reason.JWKS_UNAVAILABLE, "获取 JWKS 失败: " + exception.getMessage());
    }
  }

  private Map<String, PublicKey> parseKeys(String body) {
    try {
      JsonNode root = MAPPER.readTree(body);
      Map<String, PublicKey> keys = new HashMap<>(8);
      for (JsonNode node : root.path("keys")) {
        String kid = node.path("kid").asText(null);
        String kty = node.path("kty").asText(null);
        if ("RSA".equals(kty)) {
          keys.put(kid, rsaKey(node));
        } else if ("EC".equals(kty)) {
          keys.put(kid, ecKey(node));
        }
        // 其他类型（含 oct 对称密钥）一律忽略：不支持即不信任。
      }
      if (keys.isEmpty()) {
        throw new OidcException(OidcException.Reason.JWKS_UNAVAILABLE, "JWKS 中没有可用的非对称密钥");
      }
      return Map.copyOf(keys);
    } catch (OidcException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new OidcException(
          OidcException.Reason.JWKS_UNAVAILABLE, "解析 JWKS 失败: " + exception.getMessage());
    }
  }

  private PublicKey rsaKey(JsonNode node) throws Exception {
    BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(node.path("n").asText()));
    BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(node.path("e").asText()));
    return KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
  }

  private PublicKey ecKey(JsonNode node) throws Exception {
    String curve = node.path("crv").asText();
    String javaCurve =
        switch (curve) {
          case "P-256" -> "secp256r1";
          case "P-384" -> "secp384r1";
          case "P-521" -> "secp521r1";
          default -> throw new OidcException(
              OidcException.Reason.UNSUPPORTED_ALGORITHM, "不支持的曲线: " + curve);
        };
    AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
    parameters.init(new ECGenParameterSpec(javaCurve));
    ECParameterSpec spec = parameters.getParameterSpec(ECParameterSpec.class);

    BigInteger x = new BigInteger(1, Base64.getUrlDecoder().decode(node.path("x").asText()));
    BigInteger y = new BigInteger(1, Base64.getUrlDecoder().decode(node.path("y").asText()));
    return KeyFactory.getInstance("EC")
        .generatePublic(new ECPublicKeySpec(new ECPoint(x, y), spec));
  }
}
