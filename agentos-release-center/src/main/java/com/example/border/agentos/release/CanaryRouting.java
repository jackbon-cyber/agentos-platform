// d:\myproject\agentos-platform\agentos-release-center\src\main\java\com\example\border\agentos\release\CanaryRouting.java
package com.example.border.agentos.release;

import com.example.border.agentos.spi.release.ReleaseEnvironment;

/**
 * 灰度路由结果。
 *
 * <p>为什么把桶值与两个版本一并返回：FDE 现场解释"为什么这个用户命中新版"
 * 必须能复现计算过程；只返回 routedVersion 会让分流成为黑盒、问题不可定位。
 *
 * @param artifactId 制品标识
 * @param environment 环境
 * @param canaryVersion 当前生效（灰度）版本
 * @param stableVersion 稳定版本；无异版历史时为空
 * @param canaryPercent 灰度百分比（0–100）
 * @param bucket 主体确定性分桶（0–99）
 * @param routedVersion 实际命中版本
 * @param route 命中通道：CANARY 或 STABLE
 */
public record CanaryRouting(
    String artifactId,
    ReleaseEnvironment environment,
    String canaryVersion,
    String stableVersion,
    int canaryPercent,
    int bucket,
    String routedVersion,
    String route) {

  /** 灰度通道标识。 */
  public static final String ROUTE_CANARY = "CANARY";

  /** 稳定通道标识。 */
  public static final String ROUTE_STABLE = "STABLE";
}
