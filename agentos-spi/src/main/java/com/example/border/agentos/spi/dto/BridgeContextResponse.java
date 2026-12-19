// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\dto\BridgeContextResponse.java
package com.example.border.agentos.spi.dto;

import java.util.List;
import java.util.Map;

/**
 * 语义上下文构建响应。
 *
 * @param workspaceId 工作空间标识
 * @param modelVersion 模型版本
 * @param generatedAt 生成时间（ISO-8601）
 * @param stages 已执行阶段
 * @param objects 对象子集
 * @param rules 规则子集
 * @param evidence 证据链
 */
public record BridgeContextResponse(
    String workspaceId,
    String modelVersion,
    String generatedAt,
    List<String> stages,
    List<BridgeContextObject> objects,
    List<String> rules,
    List<BridgeContextEvidence> evidence) {

  public BridgeContextResponse {
    stages = stages == null ? List.of() : List.copyOf(stages);
    objects = objects == null ? List.of() : List.copyOf(objects);
    rules = rules == null ? List.of() : List.copyOf(rules);
    evidence = evidence == null ? List.of() : List.copyOf(evidence);
  }

  /**
   * 上下文对象。
   *
   * @param id 对象标识
   * @param type 对象类型
   * @param properties 属性
   */
  public record BridgeContextObject(String id, String type, Map<String, Object> properties) {
    public BridgeContextObject {
      properties = properties == null ? Map.of() : Map.copyOf(properties);
    }
  }

  /**
   * 上下文证据。
   *
   * @param subject 主体
   * @param source 来源
   * @param modelVersion 模型版本
   */
  public record BridgeContextEvidence(String subject, String source, String modelVersion) {}
}
