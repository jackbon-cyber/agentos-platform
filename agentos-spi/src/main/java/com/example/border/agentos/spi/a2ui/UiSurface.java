// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\a2ui\UiSurface.java
package com.example.border.agentos.spi.a2ui;

import java.util.List;

/**
 * 一个界面表面：智能体对一次结果的完整界面描述。
 *
 * <p>为什么表面自带标识与标题：前端需要区分「同一会话中的多次结果」，
 * 也需要在不渲染内容的情况下展示概览。
 *
 * @param id 表面标识
 * @param title 标题
 * @param components 组件列表
 */
public record UiSurface(String id, String title, List<UiComponent> components) {

  public UiSurface {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("表面 id 不能为空");
    }
    if (title == null || title.isBlank()) {
      throw new IllegalArgumentException("表面 title 不能为空");
    }
    components = components == null ? List.of() : List.copyOf(components);
  }
}
