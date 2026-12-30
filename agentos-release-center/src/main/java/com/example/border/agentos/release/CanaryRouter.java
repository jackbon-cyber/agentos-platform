// d:\myproject\agentos-platform\agentos-release-center\src\main\java\com\example\border\agentos\release\CanaryRouter.java
package com.example.border.agentos.release;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * 灰度流量路由执行器。
 *
 * <p>为什么用 SHA-256 确定性分桶而不是随机：同一主体必须稳定命中同一版本，
 * 否则用户在新旧版本间抖动，现场问题不可复现、不可解释。
 * 只读发布历史，不写发布记录——路由不是发布动作。
 */
public final class CanaryRouter {

  private final ReleaseService service;

  /**
   * 构造路由执行器。
   *
   * @param service 发布服务（复用其历史语义）
   */
  public CanaryRouter(ReleaseService service) {
    if (service == null) {
      throw new IllegalArgumentException("发布服务不能为空");
    }
    this.service = service;
  }

  /**
   * 计算主体在某制品某环境的路由结果。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @param tenantId 租户标识（参与分桶键）
   * @param subjectKey 主体标识（用户/会话等稳定标识）
   * @return 路由结果（含桶值与两端版本，可复现）
   * @throws BridgeException 主体为空（400）或从未发布（404）
   */
  public CanaryRouting route(
      String artifactId, ReleaseEnvironment environment, String tenantId, String subjectKey) {
    if (subjectKey == null || subjectKey.isBlank()) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "subjectKey 不能为空");
    }
    List<ReleaseRecord> history = service.history(artifactId, environment);
    if (history.isEmpty()) {
      throw new BridgeException(
          AgentOsErrorCode.RELEASE_VERSION_NOT_FOUND,
          "制品从未发布: " + artifactId + " @ " + environment);
    }
    ReleaseRecord current = history.get(0);
    String stableVersion = null;
    for (ReleaseRecord record : history) {
      if (!record.version().equals(current.version())) {
        stableVersion = record.version();
        break;
      }
    }
    int bucket = bucketOf(tenantId, subjectKey);
    boolean hitCanary = stableVersion == null || bucket < current.canaryPercent();
    String routed = hitCanary ? current.version() : stableVersion;
    String route = hitCanary ? CanaryRouting.ROUTE_CANARY : CanaryRouting.ROUTE_STABLE;
    return new CanaryRouting(
        artifactId,
        environment,
        current.version(),
        stableVersion,
        current.canaryPercent(),
        bucket,
        routed,
        route);
  }

  /** 分桶键取租户+主体；租户为空时用空串占位，保证可复现。 */
  static int bucketOf(String tenantId, String subjectKey) {
    String key = (tenantId == null ? "" : tenantId) + ":" + subjectKey;
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
      int value = ((digest[0] & 0xFF) << 8) | (digest[1] & 0xFF);
      return value % 100;
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 不可用", e);
    }
  }
}
