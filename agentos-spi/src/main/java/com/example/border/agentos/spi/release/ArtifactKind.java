// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\release\ArtifactKind.java
package com.example.border.agentos.spi.release;

/**
 * 制品类型。
 *
 * <p>为什么用枚举而不是自由字符串：类型决定前端分组与后端校验，
 * 自由字符串会让拼写错误变成「一个看不到的新类型」，而不是明确的 400。
 */
public enum ArtifactKind {

  /** 本体模型。 */
  ONTOLOGY,

  /** 智能体配置。 */
  AGENT,

  /** 业务动作定义。 */
  ACTION,

  /** 执行策略。 */
  POLICY
}
