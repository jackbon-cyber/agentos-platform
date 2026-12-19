// d:\myproject\agentos-platform\agentos-ontology-bridge\src\test\java\com\example\border\agentos\bridge\ontology\OntologyContextAdapterTest.java
package com.example.border.agentos.bridge.ontology;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.platform.context.pipeline.ContextEvidence;
import com.example.border.platform.context.pipeline.ContextObject;
import com.example.border.platform.context.pipeline.ContextPackage;
import com.example.border.platform.context.pipeline.ContextPipeline;
import com.example.border.platform.context.pipeline.ContextRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 上下文适配器测试。
 *
 * <p>为什么用 mock 的 pipeline：本类的职责只是「请求转换 + 响应映射 + 前置校验」，
 * 真实 pipeline 的行为由上游自己的测试保证；这里验证映射是否逐字段正确。
 */
class OntologyContextAdapterTest {

  private static final String MODEL_VERSION = "ontology-v3";

  private ContextPackage packageOf(List<ContextObject> objects) {
    return new ContextPackage(
        "ws-a",
        List.of("TASK_ANALYSIS", "PERMISSION_FILTERING", "PACKAGE_BUILD"),
        MODEL_VERSION,
        Instant.parse("2026-12-19T08:00:00Z"),
        objects,
        List.of("high_risk"),
        List.of(new ContextEvidence("Customer:C001", "high_risk@v1", MODEL_VERSION)));
  }

  @Test
  @DisplayName("正常请求：逐字段映射 ContextPackage 到响应")
  void mapsPackageToResponse() {
    ContextPipeline pipeline = mock(ContextPipeline.class);
    when(pipeline.build(any(ContextRequest.class)))
        .thenReturn(packageOf(List.of(
            new ContextObject("C001", "Customer", Map.of("credit_level", "LOW")))));

    OntologyContextAdapter adapter = new OntologyContextAdapter(pipeline, MODEL_VERSION);
    BridgeContextResponse response = adapter.build(
        new BridgeContextRequest("t-1", "ws-a", "查询高风险客户订单", Map.of("customer_id", "C001")));

    assertThat(response.workspaceId()).isEqualTo("ws-a");
    assertThat(response.modelVersion()).isEqualTo(MODEL_VERSION);
    assertThat(response.generatedAt()).isEqualTo("2026-12-19T08:00:00Z");
    assertThat(response.stages()).contains("PERMISSION_FILTERING");
    assertThat(response.objects()).hasSize(1);
    assertThat(response.objects().getFirst().id()).isEqualTo("C001");
    assertThat(response.objects().getFirst().type()).isEqualTo("Customer");
    assertThat(response.objects().getFirst().properties()).containsEntry("credit_level", "LOW");
    assertThat(response.rules()).containsExactly("high_risk");
    assertThat(response.evidence()).hasSize(1);
    assertThat(response.evidence().getFirst().subject()).isEqualTo("Customer:C001");
    assertThat(response.evidence().getFirst().source()).isEqualTo("high_risk@v1");
  }

  @Test
  @DisplayName("task 为空：抛 TASK_REQUIRED 且不调用 pipeline")
  void blankTaskDoesNotCallPipeline() {
    ContextPipeline pipeline = mock(ContextPipeline.class);
    OntologyContextAdapter adapter = new OntologyContextAdapter(pipeline, MODEL_VERSION);

    assertThatThrownBy(() -> adapter.build(
        new BridgeContextRequest("t-1", "ws-a", " ", Map.of())))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.TASK_REQUIRED);

    // 为何断言 never：前置校验若在校验前就调用上游，会产生无意义的查询与日志噪音。
    verify(pipeline, never()).build(any());
  }

  @Test
  @DisplayName("workspaceId 为空：抛 WORKSPACE_REQUIRED 且不调用 pipeline")
  void blankWorkspaceDoesNotCallPipeline() {
    ContextPipeline pipeline = mock(ContextPipeline.class);
    OntologyContextAdapter adapter = new OntologyContextAdapter(pipeline, MODEL_VERSION);

    assertThatThrownBy(() -> adapter.build(
        new BridgeContextRequest("t-1", "", "任务", Map.of())))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.WORKSPACE_REQUIRED);

    verify(pipeline, never()).build(any());
  }

  @Test
  @DisplayName("上游抛异常：包装为 UPSTREAM_FAILURE 而不是泄漏原始异常")
  void upstreamFailureWrapped() {
    ContextPipeline pipeline = mock(ContextPipeline.class);
    when(pipeline.build(any(ContextRequest.class)))
        .thenThrow(new IllegalStateException("数据库不可用"));

    OntologyContextAdapter adapter = new OntologyContextAdapter(pipeline, MODEL_VERSION);

    assertThatThrownBy(() -> adapter.build(
        new BridgeContextRequest("t-1", "ws-a", "任务", Map.of())))
        .isInstanceOf(BridgeException.class)
        .extracting(e -> ((BridgeException) e).errorCode())
        .isEqualTo(AgentOsErrorCode.UPSTREAM_FAILURE);
  }
}
