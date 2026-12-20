// d:\myproject\agentos-platform\agentos-ontology-bridge\src\main\java\com\example\border\agentos\bridge\ontology\action\PostconditionRuleRegistry.java
package com.example.border.agentos.bridge.ontology.action;

import com.example.border.agentos.spi.postcondition.PostconditionRule;
import java.util.List;
import java.util.Optional;

/**
 * 回查规则来源。
 *
 * <p>为什么是端口而不是直接查库：规则可能来自数据库、配置中心或制品发布，
 * 守卫只关心「这个动作的规则是什么」，不关心它存在哪里。
 */
public interface PostconditionRuleRegistry {

  /**
   * 查询动作的回查规则。
   *
   * @param tenantId 租户标识
   * @param actionId 动作标识
   * @return 规则；未配置时为空
   */
  Optional<PostconditionRule> find(String tenantId, String actionId);

  /**
   * 列出某租户的全部规则。
   *
   * @param tenantId 租户标识
   * @return 规则列表
   */
  List<PostconditionRule> list(String tenantId);

  /**
   * 新增或更新一个动作的规则。
   *
   * @param tenantId 租户标识
   * @param rule 规则
   */
  void save(String tenantId, PostconditionRule rule);

  /**
   * 删除一个动作的规则。
   *
   * @param tenantId 租户标识
   * @param actionId 动作标识
   * @return 实际删除的行数
   */
  int delete(String tenantId, String actionId);
}
