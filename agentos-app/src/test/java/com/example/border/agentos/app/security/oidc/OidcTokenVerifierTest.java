// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\security\oidc\OidcTokenVerifierTest.java
package com.example.border.agentos.app.security.oidc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * OIDC 令牌校验测试。
 *
 * <p>为什么用真实的 RSA 密钥对而不是替身：签名校验本身就是要验证的东西，
 * 用替身等于只测了「有没有调用 verify」。
 */
class OidcTokenVerifierTest {

  private static final String ISSUER = "https://idp.example.com";
  private static final String CLIENT_ID = "agentos";
  private static final String KID = "key-1";
  private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

  private static KeyPair keyPair;
  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

  @BeforeAll
  static void generateKey() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    keyPair = generator.generateKeyPair();
  }

  private OidcProperties properties() {
    return new OidcProperties(
        OidcProperties.Mode.OIDC,
        ISSUER,
        CLIENT_ID,
        "https://idp.example.com/jwks",
        Duration.ofSeconds(60),
        Duration.ofMinutes(5),
        "workspace_id",
        "role",
        Map.of(),
        Map.of());
  }

  private JwksKeySource keySource() {
    PublicKey publicKey = keyPair.getPublic();
    return (keyId, algorithm) -> publicKey;
  }

  private OidcTokenVerifier verifier() {
    return new OidcTokenVerifier(properties(), keySource(), clock);
  }

  private String token(Map<String, Object> claims, String algorithm) throws Exception {
    return token(claims, algorithm, keyPair);
  }

  private String token(Map<String, Object> claims, String algorithm, KeyPair signingKey)
      throws Exception {
    String header = b64(MAPPER.writeValueAsBytes(Map.of("alg", algorithm, "kid", KID)));
    String payload = b64(MAPPER.writeValueAsBytes(claims));
    String signingInput = header + "." + payload;
    Signature signature = Signature.getInstance("SHA256withRSA");
    signature.initSign(signingKey.getPrivate());
    signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
    return signingInput + "." + b64(signature.sign());
  }

  private static String b64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private Map<String, Object> validClaims() {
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
  @DisplayName("合法令牌：验签与声明均通过")
  void validTokenAccepted() throws Exception {
    Map<String, Object> claims = verifier().verify(token(validClaims(), "RS256"));

    assertThat(OidcTokenVerifier.subject(claims)).isEqualTo("user-1");
  }

  @Test
  @DisplayName("伪造签名：用另一把密钥签名的令牌被拒绝")
  void forgedSignatureRejected() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    KeyPair attacker = generator.generateKeyPair();

    // 关键：攻击者能构造完全合法的载荷，但没有对应私钥就过不了验签。
    assertThatThrownBy(() -> verifier().verify(token(validClaims(), "RS256", attacker)))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.BAD_SIGNATURE);
  }

  @Test
  @DisplayName("算法混淆：把 alg 改成 none 的令牌被拒绝")
  void noneAlgorithmRejected() throws Exception {
    Map<String, Object> claims = validClaims();
    String header = b64(MAPPER.writeValueAsBytes(Map.of("alg", "none")));
    String payload = b64(MAPPER.writeValueAsBytes(claims));
    String unsigned = header + "." + payload + ".";

    assertThatThrownBy(() -> verifier().verify(unsigned))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.UNSUPPORTED_ALGORITHM);
  }

  @Test
  @DisplayName("算法混淆：HS256（用公钥当 HMAC 密钥）被拒绝")
  void hmacAlgorithmRejected() throws Exception {
    String header = b64(MAPPER.writeValueAsBytes(Map.of("alg", "HS256", "kid", KID)));
    String payload = b64(MAPPER.writeValueAsBytes(validClaims()));
    String signingInput = header + "." + payload;

    // 攻击者常把 JWKS 里的公钥当作 HMAC 密钥来伪造签名，这里连算法都不接受。
    javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
    mac.init(
        new javax.crypto.spec.SecretKeySpec(
            keyPair.getPublic().getEncoded(), "HmacSHA256"));
    String forged = signingInput + "." + b64(mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII)));

    assertThatThrownBy(() -> verifier().verify(forged))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.UNSUPPORTED_ALGORITHM);
  }

  @Test
  @DisplayName("已过期令牌被拒绝")
  void expiredRejected() throws Exception {
    Map<String, Object> claims = validClaims();
    claims.put("exp", NOW.minusSeconds(120).getEpochSecond());

    assertThatThrownBy(() -> verifier().verify(token(claims, "RS256")))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.EXPIRED);
  }

  @Test
  @DisplayName("签发者不匹配被拒绝（不能被前缀伪装）")
  void issuerMismatchRejected() throws Exception {
    Map<String, Object> claims = validClaims();
    // 前缀相同的恶意签发者：精确匹配才能挡住。
    claims.put("iss", ISSUER + ".evil.com");

    assertThatThrownBy(() -> verifier().verify(token(claims, "RS256")))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.BAD_ISSUER);
  }

  @Test
  @DisplayName("受众不匹配被拒绝")
  void audienceMismatchRejected() throws Exception {
    Map<String, Object> claims = validClaims();
    claims.put("aud", "another-app");

    assertThatThrownBy(() -> verifier().verify(token(claims, "RS256")))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.BAD_AUDIENCE);
  }

  @Test
  @DisplayName("aud 为数组时只要包含本应用即通过")
  void audienceArrayAccepted() throws Exception {
    Map<String, Object> claims = validClaims();
    claims.put("aud", java.util.List.of("another-app", CLIENT_ID));

    assertThat(verifier().verify(token(claims, "RS256"))).containsKey("sub");
  }

  @Test
  @DisplayName("缺少 exp 被拒绝（不能把无过期令牌当成永久有效）")
  void missingExpRejected() throws Exception {
    Map<String, Object> claims = validClaims();
    claims.remove("exp");

    assertThatThrownBy(() -> verifier().verify(token(claims, "RS256")))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.MISSING_CLAIM);
  }

  @Test
  @DisplayName("结构非法：段数不足被拒绝")
  void malformedRejected() {
    assertThatThrownBy(() -> verifier().verify("only.two"))
        .isInstanceOf(OidcException.class)
        .extracting(e -> ((OidcException) e).reason())
        .isEqualTo(OidcException.Reason.MALFORMED);
  }
}
