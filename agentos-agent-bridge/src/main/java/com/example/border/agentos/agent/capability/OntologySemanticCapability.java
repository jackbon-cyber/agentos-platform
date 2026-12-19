// d:\myproject\agentos-platform\agentos-agent-bridge\src\main\java\com\example\border\agentos\agent\capability\OntologySemanticCapability.java
package com.example.border.agentos.agent.capability;

import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import io.github.itaudio.agentplatform.spi.capability.AgentBuilder;
import io.github.itaudio.agentplatform.spi.capability.AgentCapability;
import io.github.itaudio.agentplatform.spi.capability.CapabilityConfig;
import io.github.itaudio.agentplatform.spi.capability.CapabilityContext;
import io.github.itaudio.agentplatform.spi.capability.PlatformAgentBuilder;
import io.github.itaudio.agentplatform.spi.capability.SubAgentDeclaration;
import io.github.itaudio.agentplatform.spi.prompt.PromptPriority;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 把本体语义子图注入智能体装配流程的能力。
 *
 * <p>为什么失败放在 {@code validate} 而不是 {@code apply}：{@code apply} 时智能体已经
 * 被部分构建，失败会留下半成品；在 {@code validate} 失败则什么都不会产生。
 *
 * <p>为什么空子图不注入片段：空片段只占 token，且会让「有语义」与「无语义」在测试中无法区分。
 */
public final class OntologySemanticCapability implements AgentCapability {

  /**
   * 能力标识。
   *
   * <p>为什么用上游契约中的 {@code rag.ontology} 而不是自造名字：
   * 上游 {@code CapabilityConfigSchema.CAPABILITY_IDS} 是装配注册表的合法值全集，
   * 自造标识会被注册表直接拒绝。
   */
  public static final String CAPABILITY_ID = "rag.ontology";

  /** 上下文请求中固定的任务描述：装配期只需要子图，不需要具体任务。 */
  private static final String ASSEMBLY_TASK = "assemble-agent-capability";

  private final OntologyContextAdapter contextAdapter;
  private final OntologyActionCatalog actionCatalog;
  private final OntologySemanticOptions options;

  /**
   * 构造能力。
   *
   * @param contextAdapter 本体上下文适配器
   * @param actionCatalog 可执行动作目录
   * @param options 配置
   */
  public OntologySemanticCapability(
      OntologyContextAdapter contextAdapter,
      OntologyActionCatalog actionCatalog,
      OntologySemanticOptions options) {
    if (contextAdapter == null || actionCatalog == null || options == null) {
      throw new IllegalArgumentException("适配器、动作目录与配置不能为空");
    }
    this.contextAdapter = contextAdapter;
    this.actionCatalog = actionCatalog;
    this.options = options;
  }

  @Override
  public String id() {
    return CAPABILITY_ID;
  }

  @Override
  public Set<String> requires() {
    // 不声明上游能力依赖：语义来源由构造器注入的适配器与动作目录提供，
    // 声明不存在的依赖会让装配器误判缺失。
    return Set.of();
  }

  @Override
  public Set<String> conflictsWith() {
    // 同一智能体只能有一份本体语义来源，否则提示中会出现互相矛盾的口径。
    return Set.of("rag.generic");
  }

  /**
   * 装配前校验并预先构建语义子图。
   *
   * <p>在这里构建而不是在 {@code apply} 中构建，是为了让上游故障在装配开始前暴露。
   *
   * @param context 装配上下文
   */
  @Override
  public void validate(CapabilityContext context) {
    buildContext();
    // 子智能体名称必须非空：空名称会产生无法被上游识别的声明。
    for (String name : options.subAgentNames()) {
      if (name == null || name.isBlank()) {
        throw new IllegalArgumentException("子智能体名称不能为空");
      }
    }
  }

  @Override
  public void apply(CapabilityContext context, AgentBuilder builder) {
    BridgeContextResponse semanticContext = buildContext();

    String prompt = renderPrompt(semanticContext);
    if (!prompt.isBlank()) {
      // RAG 优先级：语义知识属于检索内容，应位于基础指令之后、当前任务之前。
      context.contributePrompt(PromptPriority.RAG, prompt);
    }

    // 去重：同一动作重复注册会让运行时不明确该调哪个。
    for (String actionId : executableActions()) {
      builder.tool(actionId, EmptyCapabilityConfig.INSTANCE);
    }

    // 子智能体只在支持该能力的构建器上装配；基础构建器没有这个能力。
    if (builder instanceof PlatformAgentBuilder platformBuilder) {
      if (!options.subAgentNames().isEmpty()) {
        platformBuilder.subagents(options.subAgentNames().stream()
            .map(name -> SubAgentDeclaration.of(name, "由本体语义能力装配的子智能体", name))
            .toList());
      }
    }
  }

  /**
   * 空配置。
   *
   * <p>为什么自己实现而不是用上游工厂：上游接口没有提供工厂方法，
   * 而工具注册需要一个非空配置对象。
   */
  private enum EmptyCapabilityConfig implements CapabilityConfig {
    INSTANCE;

    @Override
    public Map<String, Object> options() {
      return Map.of();
    }
  }

  /** 构建语义子图；上游失败统一转成带原因的异常。 */
  private BridgeContextResponse buildContext() {
    try {
      return contextAdapter.build(new BridgeContextRequest(
          null, options.workspaceId(), ASSEMBLY_TASK, Map.of()));
    } catch (RuntimeException exception) {
      throw new IllegalStateException(
          "本体上下文构建失败: " + exception.getMessage(), exception);
    }
  }

  /** 可执行动作，保持稳定顺序并去重。 */
  private Set<String> executableActions() {
    List<String> actions = actionCatalog.executableActions(options.workspaceId());
    Set<String> unique = new LinkedHashSet<>();
    for (String action : actions) {
      if (action != null && !action.isBlank()) {
        unique.add(action);
      }
    }
    return unique;
  }

  /**
   * 渲染语义片段。
   *
   * <p>为什么用纯文本而不是结构化格式：提示是给模型读的自然语言，
   * 结构化 JSON 只会增加 token 且降低可读性。
   */
  private String renderPrompt(BridgeContextResponse semanticContext) {
    List<BridgeContextResponse.BridgeContextObject> objects = semanticContext.objects();
    List<String> rules = semanticContext.rules();
    if (objects.isEmpty() && rules.isEmpty()) {
      return "";
    }

    StringBuilder prompt = new StringBuilder("## 本体语义上下文\n");
    prompt.append("模型版本: ").append(semanticContext.modelVersion()).append('\n');

    objects.stream()
        .limit(options.maxObjects())
        .forEach(object -> prompt
            .append("- 对象 ").append(object.id())
            .append("（类型 ").append(object.type()).append("）\n"));

    rules.stream()
        .limit(options.maxRules())
        .forEach(rule -> prompt.append("- 规则 ").append(rule).append('\n'));

    return prompt.toString().strip();
  }
}
