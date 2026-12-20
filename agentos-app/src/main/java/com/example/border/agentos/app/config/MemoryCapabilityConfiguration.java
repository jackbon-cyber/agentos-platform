// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\MemoryCapabilityConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.agent.memory.TenantScopeResolver;
import com.example.border.platform.model.TenantContext;
import io.github.itaudio.agentplatform.core.capability.memory.EpisodicMemoryCapability;
import io.github.itaudio.agentplatform.core.capability.memory.LongTermMemoryCapability;
import io.github.itaudio.agentplatform.core.capability.memory.ShortTermMemoryCapability;
import io.github.itaudio.agentplatform.core.capability.memory.WorkingMemoryCapability;
import io.github.itaudio.agentplatform.spi.capability.AgentCapability;
import io.github.itaudio.agentplatform.spi.memory.InMemoryEpisodicStore;
import io.github.itaudio.agentplatform.spi.memory.InMemoryLongTermStore;
import io.github.itaudio.agentplatform.spi.memory.ScopeResolver;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 记忆能力装配。
 *
 * <p>为什么默认关闭：记忆会持久化用户内容，默认开启等于默认收集。
 * 必须由部署方显式开启并同时确定存储与保留策略。
 *
 * <p>为什么用条件化 Bean 而不是「存在但不用」：
 * 存在的 Bean 会被其他组件误注入，关闭必须是「真的不存在」。
 *
 * <p>为什么不自建记忆抽象：上游已提供四类能力、存储适配器与巩固调度，
 * 重造会产生两套语义并分裂记忆。
 */
@Configuration
@ConditionalOnProperty(name = "agentos.memory.enabled", havingValue = "true")
public class MemoryCapabilityConfiguration {

  /**
   * 记忆作用域解析器：租户来自服务端会话上下文。
   *
   * <p>它是所有存储的前置依赖：存储按作用域隔离数据，
   * 没有解析器就无从确定数据属于谁。
   *
   * @param tenantContext 请求级租户上下文
   * @param ownerKey 所有者键
   * @return 解析器
   */
  @Bean
  public ScopeResolver memoryScopeResolver(
      TenantContext tenantContext,
      @Value("${agentos.memory.owner-key:demo-user}") String ownerKey) {
    return new TenantScopeResolver(tenantContext, ownerKey);
  }

  /**
   * 短期记忆能力。
   *
   * @param maxMessages 最大消息数
   * @param maxTokens 最大 token 数
   * @return 能力
   */
  @Bean
  public AgentCapability shortTermMemoryCapability(
      @Value("${agentos.memory.short-term.max-messages:20}") int maxMessages,
      @Value("${agentos.memory.short-term.max-tokens:4000}") int maxTokens) {
    requirePositive(maxMessages, "agentos.memory.short-term.max-messages");
    requirePositive(maxTokens, "agentos.memory.short-term.max-tokens");
    return new ShortTermMemoryCapability();
  }

  /**
   * 工作记忆能力。
   *
   * @return 能力
   */
  @Bean
  public AgentCapability workingMemoryCapability() {
    return new WorkingMemoryCapability();
  }

  /**
   * 情景记忆能力。
   *
   * <p>为什么用内存存储：持久化存储（mem0）需要外部服务；
   * 这里的装配目标是让能力可用，存储由部署方按需替换。
   *
   * @param scopeResolver 作用域解析器
   * @param topK 召回数量
   * @param halfLifeHours 半衰期小时
   * @param minWeight 最小权重
   * @return 能力
   */
  @Bean
  public AgentCapability episodicMemoryCapability(
      ScopeResolver scopeResolver,
      @Value("${agentos.memory.episodic.top-k:5}") int topK,
      @Value("${agentos.memory.episodic.half-life-hours:24}") int halfLifeHours,
      @Value("${agentos.memory.episodic.min-weight:0.1}") double minWeight) {
    requirePositive(topK, "agentos.memory.episodic.top-k");
    requirePositive(halfLifeHours, "agentos.memory.episodic.half-life-hours");
    requireUnitInterval(minWeight, "agentos.memory.episodic.min-weight");
    return new EpisodicMemoryCapability(new InMemoryEpisodicStore(scopeResolver));
  }

  /**
   * 长期记忆能力。
   *
   * @param scopeResolver 作用域解析器
   * @param topK 检索数量
   * @param halfLifeHours 半衰期小时
   * @param minWeight 最小权重
   * @return 能力
   */
  @Bean
  public AgentCapability longTermMemoryCapability(
      ScopeResolver scopeResolver,
      @Value("${agentos.memory.long-term.top-k:5}") int topK,
      @Value("${agentos.memory.long-term.half-life-hours:168}") int halfLifeHours,
      @Value("${agentos.memory.long-term.min-weight:0.1}") double minWeight) {
    requirePositive(topK, "agentos.memory.long-term.top-k");
    requirePositive(halfLifeHours, "agentos.memory.long-term.half-life-hours");
    requireUnitInterval(minWeight, "agentos.memory.long-term.min-weight");
    return new LongTermMemoryCapability(
        new InMemoryLongTermStore(scopeResolver), Clock.systemUTC());
  }

  private static void requirePositive(int value, String name) {
    if (value <= 0) {
      throw new IllegalArgumentException(name + " 必须大于 0，当前: " + value);
    }
  }

  private static void requireUnitInterval(double value, String name) {
    if (value < 0 || value > 1) {
      throw new IllegalArgumentException(name + " 必须在 [0,1] 区间，当前: " + value);
    }
  }
}
