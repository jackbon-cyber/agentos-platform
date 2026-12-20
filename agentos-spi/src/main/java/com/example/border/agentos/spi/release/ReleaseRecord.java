// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\release\ReleaseRecord.java
package com.example.border.agentos.spi.release;

import java.time.Instant;

/**
 * 一次发布记录。
 *
 * <p>为什么回滚也记成一条发布记录：回滚本身就是一次对生效版本的变更，
 * 只有同一张表才能回答「某环境在某个时刻的生效版本是哪一个」。
 *
 * @param artifactId 制品标识
 * @param version 发布的版本号
 * @param environment 目标环境
 * @param canaryPercent 灰度比例（0–100）
 * @param operator 操作者
 * @param rollback 是否为回滚操作
 * @param releasedAt 发布时间
 */
public record ReleaseRecord(
    String artifactId,
    String version,
    ReleaseEnvironment environment,
    int canaryPercent,
    String operator,
    boolean rollback,
    Instant releasedAt) {

  public ReleaseRecord {
    if (artifactId == null || artifactId.isBlank()) {
      throw new IllegalArgumentException("artifactId 不能为空");
    }
    if (version == null || version.isBlank()) {
      throw new IllegalArgumentException("version 不能为空");
    }
    if (environment == null) {
      throw new IllegalArgumentException("environment 不能为空");
    }
    if (canaryPercent < 0 || canaryPercent > 100) {
      throw new IllegalArgumentException("灰度比例必须在 0 到 100 之间");
    }
    releasedAt = releasedAt == null ? Instant.now() : releasedAt;
  }
}
