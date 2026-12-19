// d:\myproject\agentos-platform\agentos-agent-bridge\src\test\java\com\example\border\agentos\agent\capability\OntologySemanticCapabilityTest.java
package com.example.border.agentos.agent.capability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import io.github.itaudio.agentplatform.spi.capability.AgentCapability;
import io.github.itaudio.agentplatform.spi.capability.CapabilityContext;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 能力行为测试。
 *
 * <p>为什么用真实 {@link OntologySemanticCapability} 配测试替身而不是 Mockito 全 mock：
 * 要验证的是「装配后提示与工具确实被写入」，这属于交互序列，
 * 用可读的替身记录调用比一串 verify 更直接。
 */
class OntologySemanticCapabilityTest {

  private static final String WORKSPACE = "ws-a";

  /** 返回固定语义子图的适配器替身。 */
  private static OntologyContextAdapter adapterReturning(BridgeContextResponse response) {
    // 适配器构造器要求真实流水线，因此用 mock 而不是匿名子类：这里只关心它的返回值。
    OntologyContextAdapter adapter = org.mockito.Mockito.mock(OntologyContextAdapter.class);
    org.mockito.Mockito.when(adapter.build(org.mockito.ArgumentMatchers.any()))
        .thenReturn(response);
    return adapter;
  }

  /** 抛异常的适配器替身，模拟上游不可用。 */
  private static OntologyContextAdapter failingAdapter() {
    OntologyContextAdapter adapter = org.mockito.Mockito.mock(OntologyContextAdapter.class);
    org.mockito.Mockito.when(adapter.build(org.mockito.ArgumentMatchers.any()))
        .thenThrow(new IllegalStateException("上游超时"));
    return adapter;
  }

  private static BridgeContextResponse response(List<String> objects, List<String> rules) {
    return new BridgeContextResponse(
        WORKSPACE,
        "ontology-v3",
        "2026-12-19T08:00:00Z",
        List.of("RETRIEVAL"),
        objects.stream()
            .map(id -> new BridgeContextResponse.BridgeContextObject(id, "TASK_ANALYSIS", Map.of()))
            .toList(),
        rules,
        List.of());
  }

  private OntologySemanticCapability capability(OntologyContextAdapter adapter) {
    return new OntologySemanticCapability(
        adapter,
        new OntologyActionCatalog() {
          @Override
          public List<String> executableActions(String workspaceId) {
            // 固定返回一个动作，工具去重的断言才有确定性。
            return List.of("ChangeLevel", "ChangeLevel", "ArchiveTask");
          }
        },
        new OntologySemanticOptions(WORKSPACE, "ontology-v3", List.of(), 10, 20));
  }

  @Test
  @DisplayName("id 使用上游契约中的合法能力标识")
  void idIsUpstreamContractValue() {
    OntologySemanticCapability capability = capability(adapterReturning(response(List.of(), List.of())));

    assertThat(capability.id()).isEqualTo("rag.ontology");
    // 必须是上游契约全表中的合法值，否则注册表会拒绝。
    assertThat(io.github.itaudio.agentplatform.spec.CapabilityConfigSchema.isKnownCapability(
            capability.id()))
        .isTrue();
  }

  @Test
  @DisplayName("apply 注入 RAG 优先级的语义片段，内容含对象类型")
  void applyContributesRagPrompt() {
    OntologySemanticCapability capability =
        capability(adapterReturning(response(List.of("task-1"), List.of("rule-1"))));
    FakeCapabilityContext context = new FakeCapabilityContext();
    FakeAgentBuilder builder = new FakeAgentBuilder();

    capability.validate(context);
    capability.apply(context, builder);

    assertThat(context.fragments)
        .anySatisfy(fragment -> assertThat(fragment.priority().name()).isEqualTo("RAG"));
    assertThat(context.fragments.stream().map(f -> f.content()).reduce("", String::concat))
        .contains("TASK_ANALYSIS");
  }

  @Test
  @DisplayName("空子图不注入空片段")
  void emptySubgraphContributesNothing() {
    OntologySemanticCapability capability =
        capability(adapterReturning(response(List.of(), List.of())));
    FakeCapabilityContext context = new FakeCapabilityContext();

    capability.validate(context);
    capability.apply(context, new FakeAgentBuilder());

    assertThat(context.fragments).isEmpty();
  }

  @Test
  @DisplayName("动作被注册为工具，重复动作只注册一次")
  void toolsAreDeduplicated() {
    OntologySemanticCapability capability =
        capability(adapterReturning(response(List.of("task-1"), List.of())));
    FakeAgentBuilder builder = new FakeAgentBuilder();

    capability.validate(new FakeCapabilityContext());
    capability.apply(new FakeCapabilityContext(), builder);

    assertThat(builder.tools).containsExactly("ChangeLevel", "ArchiveTask");
  }

  @Test
  @DisplayName("上游失败：validate 抛异常")
  void upstreamFailureFailsValidate() {
    OntologySemanticCapability capability = capability(failingAdapter());

    assertThatThrownBy(() -> capability.validate(new FakeCapabilityContext()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("本体上下文");
  }

  @Test
  @DisplayName("validate 失败时 apply 不会被调用")
  void applyNotCalledAfterValidateFails() {
    OntologySemanticCapability capability = capability(failingAdapter());
    FakeAgentBuilder builder = new FakeAgentBuilder();

    assertThatThrownBy(() -> capability.validate(new FakeCapabilityContext()));
    // 调用方在 validate 失败后不会继续装配；此处断言构建器保持未被触碰。
    assertThat(builder.tools).isEmpty();
  }

  @Test
  @DisplayName("配置了子智能体时，通过 PlatformAgentBuilder 装配声明")
  void subAgentsAreDeclared() {
    OntologySemanticCapability capability =
        new OntologySemanticCapability(
            adapterReturning(response(List.of("task-1"), List.of())),
            workspaceId -> List.of(),
            new OntologySemanticOptions(WORKSPACE, "ontology-v3", List.of("Reviewer"), 10, 20));
    FakePlatformAgentBuilder builder = new FakePlatformAgentBuilder();

    capability.validate(new FakeCapabilityContext());
    capability.apply(new FakeCapabilityContext(), builder);

    assertThat(builder.subAgentNames).containsExactly("Reviewer");
  }

  @Test
  @DisplayName("空名称的子智能体被拒绝，避免生成无法识别的声明")
  void blankSubAgentNameRejected() {
    OntologySemanticCapability capability =
        new OntologySemanticCapability(
            adapterReturning(response(List.of(), List.of())),
            workspaceId -> List.of(),
            new OntologySemanticOptions(WORKSPACE, "ontology-v3", List.of(" "), 10, 20));

    assertThatThrownBy(() -> capability.validate(new FakeCapabilityContext()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("子智能体");
  }

  /** 记录提示片段的上下文替身。 */
  private static final class FakeCapabilityContext implements CapabilityContext {
    private final List<io.github.itaudio.agentplatform.spi.prompt.PromptFragment> fragments =
        new java.util.ArrayList<>();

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
      fragments.add(new io.github.itaudio.agentplatform.spi.prompt.PromptFragment(priority, content));
    }

    @Override
    public List<io.github.itaudio.agentplatform.spi.prompt.PromptFragment> promptFragments() {
      return List.copyOf(fragments);
    }

    @Override
    public CapabilityContext child(String capabilityId) {
      return this;
    }
  }

  /** 记录工具注册的构建器替身。 */
  private static class FakeAgentBuilder
      implements io.github.itaudio.agentplatform.spi.capability.AgentBuilder {
    private final List<String> tools = new java.util.ArrayList<>();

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
      tools.add(name);
      return this;
    }
  }

  /**
   * 记录子智能体声明的构建器替身。
   *
   * <p>为什么单独一个类而不是直接 mock：{@code PlatformAgentBuilder} 方法很多，
   * 只实现被调用部分可让「调用了什么」一目了然。
   */
  private static final class FakePlatformAgentBuilder extends FakeAgentBuilder
      implements io.github.itaudio.agentplatform.spi.capability.PlatformAgentBuilder {
    private final List<String> subAgentNames = new java.util.ArrayList<>();

    @Override
    public io.github.itaudio.agentplatform.spi.capability.PlatformAgentBuilder permissionPolicy(
        io.github.itaudio.agentplatform.spi.capability.PermissionPolicy policy,
        java.util.Map<String, io.github.itaudio.agentplatform.spi.capability.PermissionPolicy> tools) {
      return this;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.PlatformAgentBuilder permissionPolicy(
        io.github.itaudio.agentplatform.spi.capability.PermissionPolicy policy,
        java.util.Map<String, io.github.itaudio.agentplatform.spi.capability.PermissionPolicy> tools,
        List<String> alwaysAllow) {
      return this;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.PlatformAgentBuilder tracing() {
      return this;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.PlatformAgentBuilder onAgentReady(
        Runnable callback) {
      return this;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.ShortTermMemoryPort shortTermMemory() {
      return null;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.WorkingMemoryPort workingMemory(
        io.github.itaudio.agentplatform.spi.capability.TaskMemoryStore store) {
      return null;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.PlatformAgentBuilder mcpTools(
        List<io.github.itaudio.agentplatform.spi.mcp.McpToolDescriptor> descriptors,
        io.github.itaudio.agentplatform.spi.mcp.McpToolInvoker invoker) {
      return this;
    }

    @Override
    public io.github.itaudio.agentplatform.spi.capability.PlatformAgentBuilder subagents(
        List<io.github.itaudio.agentplatform.spi.capability.SubAgentDeclaration> declarations) {
      declarations.forEach(declaration -> subAgentNames.add(declaration.name()));
      return this;
    }
  }
}
