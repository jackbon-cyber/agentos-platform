// d:\myproject\agentos-platform\agentos-wiki-bridge\src\main\java\com\example\border\agentos\bridge\wiki\WikiBridgeClient.java
package com.example.border.agentos.bridge.wiki;

import java.util.List;
import java.util.Map;

/**
 * 组合根访问 wiki-service 的桥接接口。
 *
 * <p>为什么抽象成接口：组合根只依赖知识获取语义，不绑定 HTTP/HMAC 细节，
 * 便于单元测试替换为内存实现，也便于阶段 2 收敛统一鉴权面（ADR-0008）。
 */
public interface WikiBridgeClient {

  /**
   * 按主题按需加载 Markdown-first 上下文。
   *
   * @param tenantId 已认证租户
   * @param topic 主题标识
   * @param documents 知识文档列表
   * @return 命中的上下文文档列表
   */
  List<Map<String, Object>> loadTopicContext(
      String tenantId, String topic, List<String> documents);

  /**
   * 摄取 Markdown 知识包。
   *
   * @param tenantId 已认证租户
   * @param documents Markdown 文档列表
   * @return 生效原始资料版本列表
   */
  List<Map<String, Object>> ingestBundle(String tenantId, List<String> documents);
}
