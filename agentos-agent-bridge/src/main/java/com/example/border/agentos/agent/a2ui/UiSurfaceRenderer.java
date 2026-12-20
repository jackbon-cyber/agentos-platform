// d:\myproject\agentos-platform\agentos-agent-bridge\src\main\java\com\example\border\agentos\agent\a2ui\UiSurfaceRenderer.java
package com.example.border.agentos.agent.a2ui;

import com.example.border.agentos.spi.a2ui.UiComponent;
import com.example.border.agentos.spi.a2ui.UiSurface;
import java.util.Arrays;
import java.util.List;

/**
 * 把 UI 表面渲染为纯文本视图。
 *
 * <p>为什么按类型分派而不是通用拼接：每种组件的字段含义不同，
 * 通用拼接只能输出键值对，无法表达表格的行列关系。
 *
 * <p>为什么未知类型抛异常：静默跳过会让用户以为智能体没有输出，
 * 而实际上是渲染器不认识这种内容。
 *
 * <p>为什么输出是纯文本：它是模型与日志都能安全消费的形式，
 * 不含任何可执行内容。
 */
public final class UiSurfaceRenderer {

  /** 表格行的分隔符。 */
  private static final String ROW_SEPARATOR = ";";

  /** 单元格与选项的分隔符。 */
  private static final String CELL_SEPARATOR = ",";

  private UiSurfaceRenderer() {
  }

  /**
   * 渲染表面。
   *
   * @param surface 表面
   * @return 纯文本视图
   * @throws IllegalArgumentException 组件类型未知
   */
  public static String render(UiSurface surface) {
    if (surface == null) {
      throw new IllegalArgumentException("表面不能为空");
    }
    StringBuilder output = new StringBuilder("# ").append(surface.title()).append('\n');
    for (UiComponent component : surface.components()) {
      output.append(renderComponent(component)).append('\n');
    }
    return output.toString().strip();
  }

  private static String renderComponent(UiComponent component) {
    return switch (component.type()) {
      case TEXT -> "- " + component.props().getOrDefault("text", "");
      case TABLE -> renderTable(component);
      case CHOICE -> renderChoice(component);
      case STATUS -> renderStatus(component);
    };
  }

  private static String renderTable(UiComponent component) {
    String columns = component.props().getOrDefault("columns", "");
    String rows = component.props().getOrDefault("rows", "");
    StringBuilder table = new StringBuilder("| ").append(columns).append(" |\n");
    Arrays.stream(rows.split(ROW_SEPARATOR))
        .filter(row -> !row.isBlank())
        .forEach(row -> table.append("| ").append(row).append(" |\n"));
    return table.toString().stripTrailing();
  }

  private static String renderChoice(UiComponent component) {
    List<String> options = Arrays.stream(
            component.props().getOrDefault("options", "").split(CELL_SEPARATOR))
        .filter(option -> !option.isBlank())
        .toList();
    StringBuilder choice = new StringBuilder("[选项]");
    for (int index = 0; index < options.size(); index++) {
      choice.append('\n').append(index + 1).append(". ").append(options.get(index).trim());
    }
    return choice.toString();
  }

  private static String renderStatus(UiComponent component) {
    String status = component.props().getOrDefault("status", "");
    String detail = component.props().getOrDefault("detail", "");
    return detail.isBlank()
        ? "[状态] " + status
        : "[状态] " + status + " - " + detail;
  }
}
