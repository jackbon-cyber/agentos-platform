// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\A2aController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.agent.a2a.AgentCardRegistry;
import com.example.border.agentos.spi.a2a.AgentCard;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A2A 智能体发现接口。
 *
 * <p>为什么需要认证：卡片暴露智能体能力与技能清单，属于内部拓扑信息。
 *
 * <p>为什么不存在时返回 404 而不是空体：调用方需要区分
 * 「没有这个智能体」与「有这个智能体但没有任何技能」。
 */
@RestController
@RequestMapping("/api/agentos/a2a/agents")
public class A2aController {

  private final AgentCardRegistry registry;

  /**
   * 构造控制器。
   *
   * @param registry 卡片注册表
   */
  public A2aController(AgentCardRegistry registry) {
    this.registry = registry;
  }

  /**
   * 列出全部智能体卡片。
   *
   * @return 卡片列表
   */
  @GetMapping
  public ResponseEntity<List<AgentCard>> list() {
    return ResponseEntity.ok(registry.listAll());
  }

  /**
   * 按名称查询卡片。
   *
   * @param name 智能体名称
   * @return 卡片或 404
   */
  @GetMapping("/{name}")
  public ResponseEntity<AgentCard> find(@PathVariable String name) {
    return registry.find(name)
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.notFound().build());
  }
}
