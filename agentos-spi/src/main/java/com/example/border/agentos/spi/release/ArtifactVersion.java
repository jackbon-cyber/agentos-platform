// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\release\ArtifactVersion.java
package com.example.border.agentos.spi.release;

import java.time.Instant;

/**
 * 一个不可变的制品版本快照。
 *
 * @param artifactId 制品标识
 * @param artifactKind 制品类型
 * @param version 版本号
 * @param contentRef 制品内容引用（存储位置，不内联内容）
 * @param description 版本说明
 * @param createdAt 创建时间
 */
public record ArtifactVersion(
    String artifactId,
    ArtifactKind artifactKind,
    String version,
    String contentRef,
    String description,
    Instant createdAt) {

  public ArtifactVersion {
    artifactId = requireText(artifactId, "artifactId");
    version = requireText(version, "version");
    contentRef = requireText(contentRef, "contentRef");
    if (artifactKind == null) {
      throw new IllegalArgumentException("artifactKind 不能为空");
    }
    createdAt = createdAt == null ? Instant.now() : createdAt;
  }

  private static String requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " 不能为空");
    }
    return value.trim();
  }
}
