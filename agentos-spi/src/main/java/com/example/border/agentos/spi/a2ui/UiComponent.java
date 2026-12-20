// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\a2ui\UiComponent.java
package com.example.border.agentos.spi.a2ui;

import java.util.Map;

/**
 * 一个界面组件：标识、类型与声明式属性。
 *
 * <p>为什么属性是字符串映射而不是强类型字段：组件形态会持续增加，
 * 强类型字段每加一种就要改契约；键名校验（禁止事件处理器）由校验器负责。
 *
 * @param id 组件标识，表面内唯一
 * @param type 组件类型
 * @param props 声明式属性
 */
public record UiComponent(String id, UiComponentType type, Map<String, String> props) {

  public UiComponent {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("组件 id 不能为空");
    }
    if (type == null) {
      throw new IllegalArgumentException("组件 type 不能为空");
    }
    props = props == null ? Map.of() : Map.copyOf(props);
  }
}
