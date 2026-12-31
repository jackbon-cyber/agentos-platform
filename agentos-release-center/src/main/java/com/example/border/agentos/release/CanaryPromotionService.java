// d:\myproject\agentos-platform\agentos-release-center\src\main\java\com\example\border\agentos\release\CanaryPromotionService.java
package com.example.border.agentos.release;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import com.example.border.agentos.spi.release.ReleaseRequest;

/**
 * 灰度晋升：只允许把当前生效版本的灰度比例往上调，且复用既有追加式发布。
 *
 * <p>为什么晋升不直接改百分比：发布历史是审计事实，
 * 晋升必须以追加一条发布记录的方式发生，才能回答“何时、由谁、从几调到几”。
 * 单调递增的守卫避免把降级伪装成晋升；降级走显式 release/rollback。
 */
public final class CanaryPromotionService {

  private final ReleaseService releaseService;

  /**
   * 构造晋升服务。
   *
   * @param releaseService 既有发布服务（复用其存在性、加锁与审计）
   */
  public CanaryPromotionService(ReleaseService releaseService) {
    if (releaseService == null) {
      throw new IllegalArgumentException("发布服务不能为空");
    }
    this.releaseService = releaseService;
  }

  /**
   * 把当前生效版本的灰度比例提升到目标值。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @param targetPercent 目标百分比（必须大于当前值且 ≤100）
   * @return 新的生效发布记录
   * @throws BridgeException 从未发布、目标非法时抛出
   */
  public ReleaseRecord promote(String artifactId, ReleaseEnvironment environment, int targetPercent) {
    if (artifactId == null || artifactId.isBlank() || environment == null) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "artifactId 与 environment 不能为空");
    }
    if (targetPercent < 0 || targetPercent > 100) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "灰度比例必须在 0 到 100 之间");
    }
    ReleaseRecord current = releaseService.current(artifactId, environment)
        .orElseThrow(() -> new BridgeException(
            AgentOsErrorCode.RELEASE_VERSION_NOT_FOUND,
            "制品从未发布: " + artifactId + " @ " + environment));
    if (targetPercent <= current.canaryPercent()) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST,
          "晋升目标必须大于当前灰度比例: current=" + current.canaryPercent() + ", target=" + targetPercent);
    }
    return releaseService.release(new ReleaseRequest(artifactId, current.version(), environment, targetPercent));
  }
}
