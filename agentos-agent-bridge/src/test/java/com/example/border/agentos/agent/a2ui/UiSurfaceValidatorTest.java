// d:\myproject\agentos-platform\agentos-agent-bridge\src\test\java\com\example\border\agentos\agent\a2ui\UiSurfaceValidatorTest.java
package com.example.border.agentos.agent.a2ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.agentos.spi.a2ui.UiComponent;
import com.example.border.agentos.spi.a2ui.UiComponentType;
import com.example.border.agentos.spi.a2ui.UiSurface;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 表面校验测试。
 *
 * <p>为什么校验必须在后端：智能体输出属于不可信输入，
 * 前端校验只影响体验，不能作为安全边界。
 */
class UiSurfaceValidatorTest {

  private static UiComponent text(String id, String content) {
    return new UiComponent(id, UiComponentType.TEXT, Map.of("text", content));
  }

  private static UiSurface surface(List<UiComponent> components) {
    return new UiSurface("surface-1", "结果", components);
  }

  @Test
  @DisplayName("合法表面：无问题")
  void validSurface() {
    assertThat(UiSurfaceValidator.validate(surface(List.of(
        text("t1", "结论：可以执行"),
        new UiComponent("tbl", UiComponentType.TABLE, Map.of(
            "columns", "名称,状态", "rows", "A,done"))))))
        .isEmpty();
  }

  @Test
  @DisplayName("空表面：报告问题")
  void emptySurfaceRejected() {
    assertThat(UiSurfaceValidator.validate(surface(List.of())))
        .anySatisfy(issue -> assertThat(issue).contains("组件"));
  }

  @Test
  @DisplayName("重复组件标识：报告重复项")
  void duplicateComponentIdRejected() {
    assertThat(UiSurfaceValidator.validate(surface(List.of(
        text("dup", "a"), text("dup", "b")))))
        .anySatisfy(issue -> assertThat(issue).contains("dup"));
  }

  @Test
  @DisplayName("文本中的 script 标签：被拒绝")
  void scriptContentRejected() {
    assertThat(UiSurfaceValidator.validate(surface(List.of(
        text("t1", "<script>alert(1)</script>")))))
        .anySatisfy(issue -> assertThat(issue).contains("t1"));
  }

  @Test
  @DisplayName("javascript: 协议：被拒绝")
  void javascriptUrlRejected() {
    assertThat(UiSurfaceValidator.validate(surface(List.of(
        text("t1", "javascript:alert(1)")))))
        .anySatisfy(issue -> assertThat(issue).contains("t1"));
  }

  @Test
  @DisplayName("事件处理器属性：被拒绝")
  void eventHandlerAttributeRejected() {
    assertThat(UiSurfaceValidator.validate(surface(List.of(
        new UiComponent("c1", UiComponentType.TEXT, Map.of("onclick", "alert(1)"))))))
        .anySatisfy(issue -> assertThat(issue).contains("onclick"));
  }

  @Test
  @DisplayName("多个问题：全部报告而不是只报第一个")
  void allIssuesReported() {
    List<String> issues = UiSurfaceValidator.validate(surface(List.of(
        text("dup", "<script>"),
        text("dup", "ok"))));

    assertThat(issues).hasSizeGreaterThanOrEqualTo(2);
  }
}
