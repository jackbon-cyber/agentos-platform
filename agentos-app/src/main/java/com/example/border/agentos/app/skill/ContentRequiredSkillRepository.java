// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\skill\ContentRequiredSkillRepository.java
package com.example.border.agentos.app.skill;

import io.github.itaudio.agentplatform.spi.skill.SkillDescriptor;
import io.github.itaudio.agentplatform.spi.skill.SkillRepository;
import java.util.List;

/**
 * 过滤掉没有内容的技能。
 *
 * <p>为什么需要：上游 JDBC 仓库会把空内容行也返回（内容被归一化为空串）。
 * 空技能会占用上下文预算却不提供任何信息，注入模型只会增加噪声。
 *
 * <p>为什么用装饰器而不是改上游：上游适配器是共享契约，
 * 该策略是 AgentOS 的部署决定，放在宿主侧才不会影响其他部署。
 */
public final class ContentRequiredSkillRepository implements SkillRepository {

  private final SkillRepository delegate;

  /**
   * 构造装饰器。
   *
   * @param delegate 实际仓库
   */
  public ContentRequiredSkillRepository(SkillRepository delegate) {
    if (delegate == null) {
      throw new IllegalArgumentException("被装饰的仓库不能为空");
    }
    this.delegate = delegate;
  }

  @Override
  public String id() {
    return delegate.id();
  }

  @Override
  public List<SkillDescriptor> load() {
    return delegate.load().stream()
        .filter(skill -> skill.content() != null && !skill.content().isBlank())
        .toList();
  }
}
