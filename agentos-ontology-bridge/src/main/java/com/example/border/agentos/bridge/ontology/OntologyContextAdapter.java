// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\OntologyContextAdapter.java
package com.example.border.agentos.bridge.ontology;

import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.dto.BridgeContextResponse.BridgeContextEvidence;
import com.example.border.agentos.spi.dto.BridgeContextResponse.BridgeContextObject;
import com.example.border.agentos.spi.dto.BridgeRequestValidator;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.platform.context.pipeline.ContextPackage;
import com.example.border.platform.context.pipeline.ContextPipeline;
import com.example.border.platform.context.pipeline.ContextRequest;
import java.util.List;

/**
 * 本体上下文适配器。
 *
 * <p>为什么只做适配：业务语义已经收敛在上游 {@link ContextPipeline} 中，
 * 这里若再实现一遍检索与过滤，就会出现两份口径。本类只负责
 * 「平台 DTO ↔ 上游 DTO」的转换与错误归一化。
 */
public class OntologyContextAdapter {

  private final ContextPipeline pipeline;
  private final String modelVersion;

  /**
   * 构造适配器。
   *
   * @param pipeline 上游上下文流水线
   * @param modelVersion 模型版本
   */
  public OntologyContextAdapter(ContextPipeline pipeline, String modelVersion) {
    if (pipeline == null) {
      throw new IllegalArgumentException("上下文流水线不能为空");
    }
    if (modelVersion == null || modelVersion.isBlank()) {
      throw new IllegalArgumentException("模型版本不能为空");
    }
    this.pipeline = pipeline;
    this.modelVersion = modelVersion;
  }

  /**
   * 构建语义上下文。
   *
   * @param request 桥接请求
   * @return 桥接响应
   * @throws BridgeException 参数非法或上游失败
   */
  public BridgeContextResponse build(BridgeContextRequest request) {
    BridgeRequestValidator.validateContext(request);

    ContextPackage built;
    try {
      built = pipeline.build(new ContextRequest(
          request.workspaceId(), request.task(), modelVersion, request.parameters()));
    } catch (RuntimeException exception) {
      // 上游异常不直接外泄：调用方需要的是「上游失败」这一稳定语义，
      // 具体原因留在服务端日志里，避免把内部实现细节暴露给前端。
      throw new BridgeException(
          AgentOsErrorCode.UPSTREAM_FAILURE, "上游上下文构建失败: " + exception.getMessage());
    }

    List<BridgeContextObject> objects = built.objects().stream()
        .map(object -> new BridgeContextObject(
            object.id(), object.objectType(), object.properties()))
        .toList();
    List<BridgeContextEvidence> evidence = built.evidence().stream()
        .map(item -> new BridgeContextEvidence(item.source(), item.rule(), item.metricVersion()))
        .toList();

    return new BridgeContextResponse(
        built.workspaceId(),
        built.modelVersion(),
        built.generatedAt() == null ? "" : built.generatedAt().toString(),
        built.stages(),
        objects,
        built.rules(),
        evidence);
  }
}
