// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\UiSurfaceController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.agent.a2ui.UiSurfaceValidator;
import com.example.border.agentos.spi.a2ui.UiSurface;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * UI 表面校验接口。
 *
 * <p>为什么非法表面返回 200 而不是 400：这是「校验结果」而非「请求错误」，
 * 调用方需要拿到逐条问题才能修正。只有请求体本身无法解析才是 400。
 */
@RestController
@RequestMapping("/api/agentos/ui/surfaces")
public class UiSurfaceController {

  /**
   * 校验表面。
   *
   * @param surface 表面
   * @return 是否合法及问题列表
   */
  @PostMapping("/validate")
  public ResponseEntity<Map<String, Object>> validate(@RequestBody UiSurface surface) {
    List<String> issues = UiSurfaceValidator.validate(surface);
    return ResponseEntity.ok(Map.of(
        "valid", issues.isEmpty(),
        "issues", issues));
  }
}
