// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\security\oidc\OidcEndToEndTest.java
package com.example.border.agentos.app.security.oidc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * OIDC 端到端测试：真实 HTTP 拉取 JWKS + 真实 RSA 验签 + 声明映射。
 *
 * <p>为什么不用替身 JWKS：公钥解析（n/e 的 Base64URL 解码、模数前导零）
 * 是最容易写错的一环，替身会让它永远正确。
 */
class OidcEndToEndTest {

  private static final String ISSUER = "https://idp.example.com";
  private static final String CLIENT_ID = "agentos";
  private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");
  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static KeyPair keyPair;
  private HttpServer server;
  private String jwksUri;

  @BeforeAll
  static void generateKey() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    keyPair = generator.generateKeyPair();
  }

  @BeforeEach
  void startJwksServer() throws Exception {
    RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
    Map<String, Object> jwk = new LinkedHashMap<>();
    jwk.put("kty", "RSA");
    jwk.put("kid", "key-1");
    jwk.put("use", "sig");
    jwk.put("n", Base64.getUrlEncoder().withoutPadding()
        .encodeToString(unsigned(publicKey.getModulus().toByteArray())));
    jwk.put("e", Base64.getUrlEncoder().withoutPadding()
        .encodeToString(unsigned(publicKey.getPublicExponent().toByteArray())));
    byte[] body = MAPPER.writeValueAsBytes(Map.of("keys", java.util.List.of(jwk)));

    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/jwks", exchange -> {
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
    });
    server.start();
    jwksUri = "http://127.0.0.1:" + server.getAddress().getPort() + "/jwks";
  }

  @AfterEach
  void stopServer() {
    if (server != null) {
      server.stop(0);
    }
  }

  /** 去掉 BigInteger 的符号位前导零：多一个 0x00 会让模数解析错误。 */
  private static byte[] unsigned(byte[] bytes) {
    if (bytes.length > 1 && bytes[0] == 0) {
      return java.util.Arrays.copyOfRange(bytes, 1, bytes.length);
    }
    return bytes;
  }

  private OidcProperties properties() {
    return new OidcProperties(
        OidcProperties.Mode.OIDC,
        ISSUER,
        CLIENT_ID,
        jwksUri,
        Duration.ofSeconds(60),
        Duration.ofMinutes(5),
        "workspace_id",
        "role",
        Map.of(),
        Map.of());
  }

  private OidcIdpAuthenticator authenticator() {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    JwksKeySource keySource = new JwksHttpKeySource(java.net.URI.create(jwksUri),
        Duration.ofMinutes(5), clock);
    OidcProperties properties = properties();
    return new OidcIdpAuthenticator(
        new OidcTokenVerifier(properties, keySource, clock), new ClaimMapper(properties));
  }

  private String token(Map<String, Object> claims) throws Exception {
    String header = b64(MAPPER.writeValueAsBytes(Map.of("alg", "RS256", "kid", "key-1")));
    String payload = b64(MAPPER.writeValueAsBytes(claims));
    String signingInput = header + "." + payload;
    Signature signature = Signature.getInstance("SHA256withRSA");
    signature.initSign(keyPair.getPrivate());
    signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
    return signingInput + "." + b64(signature.sign());
  }

  private static String b64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private Map<String, Object> claims() {
    Map<String, Object> claims = new LinkedHashMap<>();
    claims.put("iss", ISSUER);
    claims.put("aud", CLIENT_ID);
    claims.put("sub", "user-1");
    claims.put("exp", NOW.plusSeconds(600).getEpochSecond());
    claims.put("workspace_id", "ws-a");
    claims.put("role", "OPERATOR");
    return claims;
  }

  @Test
  @DisplayName("完整链路：HTTP 取 JWKS → 验签 → 映射出身份")
  void fullChain() throws Exception {
    ClaimMapper.MappedIdentity identity =
        authenticator().authenticate("被忽略的用户", token(claims()));

    // 身份来自令牌的 sub，而不是调用方传入的值。
    assertThat(identity.userId()).isEqualTo("user-1");
    assertThat(identity.workspaceId()).isEqualTo("ws-a");
    assertThat(identity.role()).isEqualTo("OPERATOR");
  }

  @Test
  @DisplayName("生产联调：篡改签名必须拒绝（真实 JWKS 拉取后验签失败）")
  void tamperedSignatureRejected() throws Exception {
    String valid = token(claims());
    String[] parts = valid.split("\\.");
    String tampered = parts[0] + "." + parts[1] + "." + parts[2] + "tamper";
    assertThatThrownBy(() -> authenticator().authenticate("user-1", tampered))
        .isInstanceOf(OidcException.class);
  }

  @Test
  @DisplayName("生产联调：缺少 workspace 声明必须拒绝")
  void missingWorkspaceClaimRejected() throws Exception {
    Map<String, Object> incomplete = claims();
    incomplete.remove("workspace_id");
    assertThatThrownBy(() -> authenticator().authenticate("user-1", token(incomplete)))
        .isInstanceOf(OidcException.class);
  }

  @Test
  @DisplayName("JWKS 不可达时必须失败，而不是跳过验签")
  void unreachableJwksFails() throws Exception {
    OidcIdpAuthenticator authenticator = authenticator();
    server.stop(0);
    server = null;

    assertThatThrownBy(() -> authenticator.authenticate("user-1", token(claims())))
        .isInstanceOf(OidcException.class);
  }
}
