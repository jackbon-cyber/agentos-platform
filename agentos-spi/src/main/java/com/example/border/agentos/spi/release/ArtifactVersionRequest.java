// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\release\ArtifactVersionRequest.java
package com.example.border.agentos.spi.release;

/**
 * 登记制品版本的请求。
 *
 * @param artifactId 制品标识
 * @param artifactKind 制品类型
 * @param version 版本号
 * @param contentRef 内容引用
 * @param description 版本说明
 */
public record ArtifactVersionRequest(
    String artifactId,
    ArtifactKind artifactKind,
    String version,
    String contentRef,
    String description) {

  /**
   * 转换为版本快照。
   *
   * @return 版本快照
   */
  public ArtifactVersion toVersion() {
    return new ArtifactVersion(artifactId, artifactKind, version, contentRef, description, null);
  }
}
