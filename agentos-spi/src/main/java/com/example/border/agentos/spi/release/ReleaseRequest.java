// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\release\ReleaseRequest.java
package com.example.border.agentos.spi.release;

/**
 * 发布请求。
 *
 * @param artifactId 制品标识
 * @param version 版本号
 * @param environment 目标环境
 * @param canaryPercent 灰度比例（0–100），为空表示全量
 */
public record ReleaseRequest(
    String artifactId, String version, ReleaseEnvironment environment, Integer canaryPercent) {

  /** 默认全量灰度比例。 */
  public static final int FULL_CANARY_PERCENT = 100;

  public ReleaseRequest {
    if (artifactId == null || artifactId.isBlank()) {
      throw new IllegalArgumentException("artifactId 不能为空");
    }
    if (version == null || version.isBlank()) {
      throw new IllegalArgumentException("version 不能为空");
    }
    if (environment == null) {
      throw new IllegalArgumentException("environment 不能为空");
    }
    int percent = canaryPercent == null ? FULL_CANARY_PERCENT : canaryPercent;
    if (percent < 0 || percent > 100) {
      throw new IllegalArgumentException("灰度比例必须在 0 到 100 之间");
    }
    canaryPercent = percent;
  }
}
