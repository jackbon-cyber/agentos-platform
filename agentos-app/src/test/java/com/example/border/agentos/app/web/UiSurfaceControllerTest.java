// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\UiSurfaceControllerTest.java
package com.example.border.agentos.app.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 表面校验端点测试。
 *
 * <p>为什么非法表面也期望 200：这是校验结果，不是请求错误，
 * 调用方需要拿到逐条问题。
 */
@WebMvcTest(UiSurfaceController.class)
class UiSurfaceControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Test
  @DisplayName("合法表面：200 且 valid 为 true")
  void validSurfaceReturnsTrue() throws Exception {
    mockMvc.perform(post("/api/agentos/ui/surfaces/validate")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"id":"s1","title":"结果","components":[
                  {"id":"t","type":"TEXT","props":{"text":"结论"}}]}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.valid").value(true))
        .andExpect(jsonPath("$.issues").isEmpty());
  }

  @Test
  @DisplayName("含 script 的表面：200 且 valid 为 false，并给出问题")
  void scriptSurfaceReturnsFalse() throws Exception {
    mockMvc.perform(post("/api/agentos/ui/surfaces/validate")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"id":"s1","title":"结果","components":[
                  {"id":"t","type":"TEXT","props":{"text":"<script>alert(1)</script>"}}]}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.valid").value(false))
        .andExpect(jsonPath("$.issues[0]").isNotEmpty());
  }

  @Test
  @DisplayName("空组件列表：200 且 valid 为 false")
  void emptyComponentsReturnsFalse() throws Exception {
    mockMvc.perform(post("/api/agentos/ui/surfaces/validate")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"id":"s1","title":"结果","components":[]}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.valid").value(false));
  }
}
