// d:\myproject\agentos-platform\agentos-agent-bridge\src\main\java\com\example\border\agentos\agent\a2a\AgentCardRegistry.java
package com.example.border.agentos.agent.a2a;

import com.example.border.agentos.spi.a2a.AgentCard;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent Card 的注册与发现。
 *
 * <p>为什么同名注册是覆盖而不是拒绝：部署时同名卡片来自同一来源，
 * 拒绝会让重启或滚动发布时注册失败。
 *
 * <p>为什么查找返回 {@link Optional}：不存在是常规结果，
 * 抛异常会迫使调用方写 try-catch，最终被吞掉。
 */
public final class AgentCardRegistry {

  private final Map<String, AgentCard> cardsByName = new ConcurrentHashMap<>(16);

  /**
   * 注册卡片，同名覆盖。
   *
   * @param card 卡片
   */
  public void register(AgentCard card) {
    if (card == null) {
      throw new IllegalArgumentException("卡片不能为空");
    }
    cardsByName.put(card.name(), card);
  }

  /**
   * 按名称查找。
   *
   * @param name 智能体名称
   * @return 卡片，不存在时为空
   */
  public Optional<AgentCard> find(String name) {
    return name == null ? Optional.empty() : Optional.ofNullable(cardsByName.get(name));
  }

  /**
   * 列出全部卡片。
   *
   * @return 不可变列表
   */
  public List<AgentCard> listAll() {
    return List.copyOf(cardsByName.values());
  }
}
