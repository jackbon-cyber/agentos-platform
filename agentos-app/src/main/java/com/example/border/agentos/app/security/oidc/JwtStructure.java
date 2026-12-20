// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\JwtStructure.java
package com.example.border.agentos.app.security.oidc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * JWT 的结构化视图：头部、载荷与签名原文。
 *
 * <p>为什么单独拆出来：解析与验签是两件事。解析只做「这段字节是否是合法 JWT」，
 * 不构成任何信任；验签与声明校验必须另行完成。把它们混在一起，
 * 很容易出现「解析成功即认为已认证」的漏洞。
 *
 * @param algorithm 头部声明的算法
 * @param keyId 头部声明的密钥标识
 * @param claims 载荷声明
 * @param signingInput 参与签名的原文（头部.载荷）
 * @param signature 签名原始字节
 */
public record JwtStructure(
    String algorithm,
    String keyId,
    Map<String, Object> claims,
    String signingInput,
    byte[] signature) {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  /**
   * 解析 JWT。
   *
   * <p>注意：本方法不做任何信任判定，调用方必须验签。
   *
   * @param token 紧凑序列化的 JWT
   * @return 结构视图
   * @throws OidcException 格式非法
   */
  public static JwtStructure parse(String token) {
    if (token == null || token.isBlank()) {
      throw new OidcException(OidcException.Reason.MALFORMED, "令牌为空");
    }
    String[] parts = token.split("\\.", -1);
    if (parts.length != 3) {
      throw new OidcException(OidcException.Reason.MALFORMED, "令牌必须由三段组成");
    }
    JsonNode header = readJson(parts[0], "头部");
    JsonNode payload = readJson(parts[1], "载荷");

    String algorithm = header.path("alg").asText(null);
    if (algorithm == null || algorithm.isBlank()) {
      throw new OidcException(OidcException.Reason.MALFORMED, "头部缺少 alg");
    }

    // 为什么不接受 none：这是 JWT 最经典的绕过手法，
    // 声明「无签名」即可伪造任意身份。
    if ("none".equalsIgnoreCase(algorithm)) {
      throw new OidcException(OidcException.Reason.UNSUPPORTED_ALGORITHM, "不接受无签名令牌");
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> claims = MAPPER.convertValue(payload, Map.class);

    return new JwtStructure(
        algorithm,
        header.path("kid").asText(null),
        claims,
        parts[0] + "." + parts[1],
        Base64.getUrlDecoder().decode(parts[2]));
  }

  private static JsonNode readJson(String segment, String what) {
    try {
      byte[] decoded = Base64.getUrlDecoder().decode(segment);
      return MAPPER.readTree(new String(decoded, StandardCharsets.UTF_8));
    } catch (RuntimeException | java.io.IOException exception) {
      throw new OidcException(
          OidcException.Reason.MALFORMED, "令牌" + what + "不是合法的 Base64URL JSON");
    }
  }
}
