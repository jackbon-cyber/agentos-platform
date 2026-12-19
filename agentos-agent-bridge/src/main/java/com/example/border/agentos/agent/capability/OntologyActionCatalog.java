// d:\myproject\agentos-platform\agentos-agent-bridge\src\main\java\com\example\border\agentos\agent\capability\OntologyActionCatalog.java
package com.example.border.agentos.agent.capability;

import java.util.List;

/**
 * 可执行本体动作的目录端口。
 *
 * <p>为什么单独抽端口：动作清单来自本体服务而不是上下文子图，
 * 混在上下文响应里会迫使适配器猜测「哪个对象可执行」。
 * 抽成端口后，工具注册只依赖一个明确的来源，也便于测试替换。
 */
public interface OntologyActionCatalog {

  /**
   * 列出指定工作空间下可执行的动作标识。
   *
   * @param workspaceId 工作空间
   * @return 动作标识列表，可能为空
   */
  List<String> executableActions(String workspaceId);
}
