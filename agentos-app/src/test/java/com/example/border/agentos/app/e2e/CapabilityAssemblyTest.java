// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\e2e\CapabilityAssemblyTest.java
package com.example.border.agentos.app.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.agent.capability.OntologySemanticCapability;
import com.example.border.agentos.app.AgentOsApplication;
import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import io.github.itaudio.agentplatform.spi.capability.AgentCapability;
import io.github.itaudio.agentplatform.spi.capability.CapabilityContext;
import io.github.itaudio.agentplatform.spi.capability.CapabilityRegistry;
import io.github.itaudio.agentplatform.spi.prompt.PromptFragment;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 能力装配的集成验证。
 *
 * <p>为什么需要这个测试：单元测试只能证明能力类本身正确，
 * 无法证明它真的被容器注册、且能借助真实的上游适配器完成装配。
 * 「写好了但没接上」是这一层最常见的失败。
 */
@SpringBootTest(classes = AgentOsApplication.class)
class CapabilityAssemblyTest {

  @Autowired
  private OntologySemanticCapability capability;

  @Autowired
  private OntologyContextAdapter contextAdapter;

  @Test
  @DisplayName("能力被容器装配，且标识与上游装配契约一致")
  void capabilityIsWired() {
    assertThat(capability).isNotNull();
    assertThat(capability.id()).isEqualTo(OntologySemanticCapability.CAPABILITY_ID);
    // 不声明不存在的能力依赖；冲突声明用于保证同一智能体只有一份本体语义来源。
    assertThat(capability.requires()).isEmpty();
    assertThat(capability.conflictsWith()).containsExactly("rag.generic");
  }

  @Test
  @DisplayName("能力可被注册到上游注册表并参与装配")
  void capabilityRegistersIntoUpstreamRegistry() {
    CapabilityRegistry registry =
        io.github.itaudio.agentplatform.core.registry.DefaultCapabilityRegistry.withAdapterBuilder();

    // 用带内容的替身适配器：真实流水线在无本体数据时返回空子图，
    // 那样只能验证「不注入」，无法验证注入路径本身。
    OntologyContextAdapter stubAdapter =
        org.mockito.Mockito.mock(OntologyContextAdapter.class);
    org.mockito.Mockito.when(stubAdapter.build(org.mockito.ArgumentMatchers.any()))
        .thenReturn(new com.example.border.agentos.spi.dto.BridgeContextResponse(
            "ws-a",
            "ontology-v3",
            "2026-12-19T08:00:00Z",
            List.of("RETRIEVAL"),
            List.of(new com.example.border.agentos.spi.dto.BridgeContextResponse.BridgeContextObject(
                "task-1", "TASK_ANALYSIS", Map.of())),
            List.of("rule-1"),
            List.of()));

    AgentCapability semanticCapability = new OntologySemanticCapability(
        stubAdapter,
        workspaceId -> List.of("ChangeLevel"),
        new com.example.border.agentos.agent.capability.OntologySemanticOptions(
            "ws-a", "ontology-v3", List.of(), 10, 10));
    registry.register(semanticCapability);

    RecordingContext context = new RecordingContext();
    semanticCapability.validate(context);
    semanticCapability.apply(context, new NoOpBuilder());

    assertThat(context.fragments).isNotEmpty();
    assertThat(context.fragments.stream().map(PromptFragment::content).reduce("", String::concat))
        .contains("本体语义上下文");
  }

  @Test
  @DisplayName("真实流水线无本体数据时，能力不注入空片段")
  void realPipelineWithoutDataContributesNothing() {
    RecordingContext context = new RecordingContext();

    capability.validate(context);
    capability.apply(context, new NoOpBuilder());

    // 空片段只占 token，且会让「有语义」与「无语义」无法区分。
    assertThat(context.fragments).isEmpty();
  }

  /** 只记录提示片段的上下文替身。 */
  private static final class RecordingContext implements CapabilityContext {
    private final List<PromptFragment> fragments = new java.util.ArrayList<>();

    @Override
    public io.github.itaudio.agentplatform.spec.AgentSpec spec() {
      return null;
    }

    @Override
    public String tenantId() {
      return "tenant-a";
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.CapabilityAudit audit() {
      return null;
    }

    @Override
    public void contributePrompt(
        io.github.itaudio.agentplatform.spi.prompt.PromptPriority priority, String content) {
      fragments.add(new PromptFragment(priority, content));
    }

    @Override
    public List<PromptFragment> promptFragments() {
      return List.copyOf(fragments);
    }

    @Override
    public CapabilityContext child(String capabilityId) {
      return this;
    }
  }

  /** 不关心写入内容的构建器替身。 */
  private static final class NoOpBuilder
      implements io.github.itaudio.agentplatform.spi.capability.AgentBuilder {

    @Override
    public io.github.itaudio.agentplatform.spi.capability.AgentBuilder name(String name) {
      return this;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.AgentBuilder sysPrompt(String prompt) {
      return this;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.AgentBuilder model(String model) {
      return this;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.AgentBuilder tool(
        String name, io.github.itaudio.agentplatform.spi.capability.CapabilityConfig config) {
      return this;
    }
  }
}
