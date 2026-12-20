// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\OidcTokenVerifier.java
package com.example.border.agentos.app.security.oidc;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OIDC 令牌校验器：验签 + 声明校验。
 *
 * <p>为什么必须校验而不仅是解析：JWT 的载荷是明文且可任意篡改的。
 * 只解析不验签，等于让调用方自己声明身份。
 *
 * <p>校验顺序刻意的：先验签，再看声明。
 * 反过来会让攻击者用伪造令牌试探声明校验的细节（例如枚举 issuer 是否匹配）。
 *
 * <p>算法白名单而不是跟随令牌头部：攻击者可以把 {@code alg} 改成 {@code HS256}
 * 并用公钥当 HMAC 密钥，或改成 {@code none}，这是知名的算法混淆攻击。
 */
public class OidcTokenVerifier {

  /** 允许的非对称算法：只看公钥可验证的算法，绝不允许 HMAC 与 none。 */
  private static final Set<String> ALLOWED_ALGORITHMS =
      Set.of("RS256", "RS384", "RS512", "ES256", "ES384", "ES512");

  /** 算法到 JCA 签名名的映射。 */
  private static final Map<String, String> JCA_NAMES =
      Map.of(
          "RS256", "SHA256withRSA",
          "RS384", "SHA384withRSA",
          "RS512", "SHA512withRSA",
          "ES256", "SHA256withECDSA",
          "ES384", "SHA384withECDSA",
          "ES512", "SHA512withECDSA");

  private static final String CLAIM_ISSUER = "iss";
  private static final String CLAIM_AUDIENCE = "aud";
  private static final String CLAIM_EXPIRES = "exp";
  private static final String CLAIM_NOT_BEFORE = "nbf";
  private static final String CLAIM_SUBJECT = "sub";

  private final OidcProperties properties;
  private final JwksKeySource keySource;
  private final Clock clock;

  /**
   * 构造校验器。
   *
   * @param properties 配置
   * @param keySource 公钥来源
   * @param clock 时钟（测试可固定）
   */
  public OidcTokenVerifier(OidcProperties properties, JwksKeySource keySource, Clock clock) {
    if (properties == null || keySource == null || clock == null) {
      throw new IllegalArgumentException("OIDC 校验组件不能为空");
    }
    this.properties = properties;
    this.keySource = keySource;
    this.clock = clock;
  }

  /**
   * 校验令牌并返回声明。
   *
   * @param token JWT
   * @return 已校验的声明
   * @throws OidcException 校验失败
   */
  public Map<String, Object> verify(String token) {
    JwtStructure jwt = JwtStructure.parse(token);

    if (!ALLOWED_ALGORITHMS.contains(jwt.algorithm())) {
      throw new OidcException(
          OidcException.Reason.UNSUPPORTED_ALGORITHM, "不支持的算法: " + jwt.algorithm());
    }

    verifySignature(jwt);
    verifyClaims(jwt.claims());
    return jwt.claims();
  }

  private void verifySignature(JwtStructure jwt) {
    PublicKey key = keySource.key(jwt.keyId(), jwt.algorithm());
    String jcaName = JCA_NAMES.get(jwt.algorithm());
    try {
      Signature signature = Signature.getInstance(jcaName);
      signature.initVerify(key);
      signature.update(jwt.signingInput().getBytes(StandardCharsets.US_ASCII));
      if (!signature.verify(jwt.signature())) {
        throw new OidcException(OidcException.Reason.BAD_SIGNATURE, "签名校验失败");
      }
    } catch (OidcException exception) {
      throw exception;
    } catch (java.security.GeneralSecurityException exception) {
      throw new OidcException(OidcException.Reason.BAD_SIGNATURE, "验签异常: " + exception.getMessage());
    }
  }

  private void verifyClaims(Map<String, Object> claims) {
    Instant now = clock.instant();
    Instant skew = now.plus(properties.clockSkew());

    Object issuer = claims.get(CLAIM_ISSUER);
    // 精确匹配：子串或前缀匹配会让 evil-issuer.example.com 通过。
    if (issuer == null || !properties.issuer().equals(issuer.toString())) {
      throw new OidcException(OidcException.Reason.BAD_ISSUER, "签发者不匹配");
    }

    if (!audiencesOf(claims).contains(properties.clientId())) {
      throw new OidcException(OidcException.Reason.BAD_AUDIENCE, "受众不匹配");
    }

    Object expires = claims.get(CLAIM_EXPIRES);
    if (!(expires instanceof Number expiresAt)) {
      throw new OidcException(OidcException.Reason.MISSING_CLAIM, "缺少 exp");
    }
    // 允许偏移：只在明确过期后才拒绝，避免 IdP 与本机的秒级偏差误杀。
    if (now.minus(properties.clockSkew()).isAfter(Instant.ofEpochSecond(expiresAt.longValue()))) {
      throw new OidcException(OidcException.Reason.EXPIRED, "令牌已过期");
    }

    Object notBefore = claims.get(CLAIM_NOT_BEFORE);
    if (notBefore instanceof Number nbf && skew.isBefore(Instant.ofEpochSecond(nbf.longValue()))) {
      throw new OidcException(OidcException.Reason.EXPIRED, "令牌尚未生效");
    }

    if (subject(claims) == null) {
      throw new OidcException(OidcException.Reason.MISSING_CLAIM, "缺少 sub");
    }
  }

  /**
   * 提取主体。
   *
   * @param claims 声明
   * @return 主体；缺失时为 {@code null}
   */
  public static String subject(Map<String, Object> claims) {
    Object subject = claims.get(CLAIM_SUBJECT);
    return subject == null || subject.toString().isBlank() ? null : subject.toString();
  }

  /**
   * 提取受众。
   *
   * <p>{@code aud} 既可能是字符串，也可能是数组；只处理一种会漏判。
   *
   * @param claims 声明
   * @return 受众列表
   */
  public static List<String> audiencesOf(Map<String, Object> claims) {
    Object audience = claims.get(CLAIM_AUDIENCE);
    if (audience == null) {
      return List.of();
    }
    if (audience instanceof Collection<?> many) {
      List<String> result = new ArrayList<>();
      for (Object item : many) {
        result.add(String.valueOf(item));
      }
      return result;
    }
    return List.of(audience.toString());
  }
}
