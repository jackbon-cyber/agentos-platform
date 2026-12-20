// d:\myproject\agentos-platform\agentos-agent-bridge\src\test\java\com\example\border\agentos\agent\a2ui\UiSurfaceRendererTest.java
package com.example.border.agentos.agent.a2ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.spi.a2ui.UiComponent;
import com.example.border.agentos.spi.a2ui.UiComponentType;
import com.example.border.agentos.spi.a2ui.UiSurface;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 表面渲染测试。
 *
 * <p>为什么未知类型要抛异常：静默跳过会让用户以为智能体没有输出，
 * 而实际上是渲染器不认识这种内容。
 */
class UiSurfaceRendererTest {

  @Test
  @DisplayName("表格组件：输出列名与每一行")
  void rendersTable() {
    UiSurface surface = new UiSurface("s1", "结果", List.of(
        new UiComponent("tbl", UiComponentType.TABLE, Map.of(
            "columns", "名称,状态", "rows", "A,done;B,pending"))));

    String rendered = UiSurfaceRenderer.render(surface);

    assertThat(rendered).contains("名称").contains("状态").contains("A").contains("pending");
  }

  @Test
  @DisplayName("文本组件：原样作为文本输出")
  void rendersText() {
    UiSurface surface = new UiSurface("s1", "结果", List.of(
        new UiComponent("t", UiComponentType.TEXT, Map.of("text", "结论"))));

    assertThat(UiSurfaceRenderer.render(surface)).contains("结论");
  }

  @Test
  @DisplayName("选项组件：输出每个选项")
  void rendersChoice() {
    UiSurface surface = new UiSurface("s1", "结果", List.of(
        new UiComponent("c", UiComponentType.CHOICE, Map.of("options", "同意,拒绝"))));

    assertThat(UiSurfaceRenderer.render(surface)).contains("同意").contains("拒绝");
  }

  @Test
  @DisplayName("标题被包含在输出中")
  void includesTitle() {
    UiSurface surface = new UiSurface("s1", "我的标题", List.of(
        new UiComponent("t", UiComponentType.TEXT, Map.of("text", "x"))));

    assertThat(UiSurfaceRenderer.render(surface)).contains("我的标题");
  }
}
