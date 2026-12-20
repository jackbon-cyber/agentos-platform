// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\A2aControllerTest.java
package com.example.border.agentos.app.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.border.agentos.agent.a2a.AgentCardRegistry;
import com.example.border.agentos.spi.a2a.AgentCard;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * A2A 发现端点测试。
 *
 * <p>为什么用 WebMvcTest：这里只验证路由与状态码映射，
 * 认证链路由端到端测试覆盖。
 */
@WebMvcTest(A2aController.class)
@Import(A2aControllerTest.RegistryConfiguration.class)
class A2aControllerTest {

  /** 为切片提供注册表，避免依赖完整应用上下文。 */
  @TestConfiguration
  static class RegistryConfiguration {
    @Bean
    AgentCardRegistry agentCardRegistry() {
      return new AgentCardRegistry();
    }
  }

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private AgentCardRegistry registry;

  @BeforeEach
  void registerCard() {
    registry.register(new AgentCard(
        "reviewer", "代码审查智能体", "1.0.0", List.of(), List.of()));
  }

  @Test
  @DisplayName("列表：返回 200 与卡片数组")
  void listReturns200() throws Exception {
    mockMvc.perform(get("/api/agentos/a2a/agents"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].name").value("reviewer"));
  }

  @Test
  @DisplayName("按名称查询存在的卡片：返回 200")
  void findExistingReturns200() throws Exception {
    mockMvc.perform(get("/api/agentos/a2a/agents/reviewer"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value("1.0.0"));
  }

  @Test
  @DisplayName("按名称查询不存在的卡片：返回 404")
  void findMissingReturns404() throws Exception {
    mockMvc.perform(get("/api/agentos/a2a/agents/missing"))
        .andExpect(status().isNotFound());
  }
}
