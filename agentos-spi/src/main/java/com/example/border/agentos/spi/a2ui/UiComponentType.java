// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\a2ui\UiComponentType.java
package com.example.border.agentos.spi.a2ui;

/**
 * 界面组件的类型白名单。
 *
 * <p>为什么是枚举而不是字符串：智能体输出属于不可信输入。
 * 枚举让「未知类型」在编译期与运行期都成为显式分支，
 * 前端不可能被诱导去渲染一个它没实现过的类型。
 */
public enum UiComponentType {

  /** 纯文本段落。属性：{@code text}。 */
  TEXT,

  /** 表格。属性：{@code columns}（逗号分隔）、{@code rows}（行以分号分隔，单元格以逗号分隔）。 */
  TABLE,

  /** 选项列表。属性：{@code options}（逗号分隔）。 */
  CHOICE,

  /** 状态标记。属性：{@code status} 与可选的 {@code detail}。 */
  STATUS
}
