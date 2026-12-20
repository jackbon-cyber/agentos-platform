// d:\myproject\agentos-platform\agentos-agent-bridge\src\main\java\com\example\border\agentos\agent\a2ui\UiSurfaceValidator.java
package com.example.border.agentos.agent.a2ui;

import com.example.border.agentos.spi.a2ui.UiComponent;
import com.example.border.agentos.spi.a2ui.UiSurface;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * UI 表面校验器。
 *
 * <p>为什么在后端校验：智能体输出属于不可信输入，
 * 前端校验只影响体验，不能作为安全边界。
 *
 * <p>为什么收集全部问题而不是遇错即停：调用方（模型或人）需要一次看到所有问题，
 * 否则会陷入「修一个、再发现一个」的循环。
 */
public final class UiSurfaceValidator {

  /** 属性键中禁止的前缀：事件处理器。 */
  private static final String EVENT_HANDLER_PREFIX = "on";

  /** 属性值中禁止的片段：脚本与伪协议。 */
  private static final List<String> FORBIDDEN_VALUE_FRAGMENTS =
      List.of("<script", "javascript:", "onerror=", "onload=");

  private UiSurfaceValidator() {
  }

  /**
   * 校验表面。
   *
   * @param surface 待校验表面
   * @return 问题列表，空表示合法
   */
  public static List<String> validate(UiSurface surface) {
    List<String> issues = new ArrayList<>();
    if (surface == null) {
      issues.add("表面不能为空");
      return List.copyOf(issues);
    }
    if (surface.components().isEmpty()) {
      issues.add("表面必须至少包含一个组件: " + surface.id());
      return List.copyOf(issues);
    }

    Set<String> seenIds = new HashSet<>(16);
    for (UiComponent component : surface.components()) {
      if (!seenIds.add(component.id())) {
        issues.add("组件标识重复: " + component.id());
      }
      validateProps(component, issues);
    }
    return List.copyOf(issues);
  }

  private static void validateProps(UiComponent component, List<String> issues) {
    for (Map.Entry<String, String> entry : component.props().entrySet()) {
      String key = entry.getKey() == null ? "" : entry.getKey();
      String value = entry.getValue() == null ? "" : entry.getValue();

      if (key.toLowerCase(Locale.ROOT).startsWith(EVENT_HANDLER_PREFIX)) {
        issues.add("组件 " + component.id() + " 含事件处理器属性: " + key);
      }
      String lowerValue = value.toLowerCase(Locale.ROOT);
      for (String fragment : FORBIDDEN_VALUE_FRAGMENTS) {
        if (lowerValue.contains(fragment)) {
          issues.add("组件 " + component.id() + " 的属性 " + key + " 含可执行内容: " + fragment);
        }
      }
    }
  }
}
