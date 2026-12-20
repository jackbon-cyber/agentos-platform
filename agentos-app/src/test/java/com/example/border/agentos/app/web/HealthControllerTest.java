// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\HealthControllerTest.java
package com.example.border.agentos.app.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.bridge.ontology.OntologyMcpAdapter;
import com.example.border.agentos.bridge.ontology.action.OntologyActionAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 健康探针测试。
 *
 * <p>为什么要测：联调与部署都依赖这个端点判断「服务是否就绪」，
 * 它一旦返回非 2xx，所有等待就绪的流程都会超时且难以定位。
 */
@WebMvcTest(HealthController.class)
class HealthControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private OntologyContextAdapter contextAdapter;

  @MockBean
  private OntologyMcpAdapter mcpAdapter;

  @MockBean
  private OntologyActionAdapter actionAdapter;

  @MockBean
  private com.example.border.agentos.app.security.oidc.IdpAuthenticator idpAuthenticator;

  @Test
  @DisplayName("GET /api/agentos/health 返回 200 与 UP")
  void healthReturnsUp() throws Exception {
    org.mockito.Mockito.when(idpAuthenticator.describe()).thenReturn("OIDC");

    mockMvc.perform(get("/api/agentos/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.component").value("agentos-app"))
        // 为什么要断言模式：演示模式不校验凭据，必须对探测方可见。
        .andExpect(jsonPath("$.idpMode").value("OIDC"));
  }
}
