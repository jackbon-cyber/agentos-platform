// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\BridgeControllerTest.java
package com.example.border.agentos.app.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.border.agentos.app.config.SecurityConfiguration;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.app.session.LoginSession;
import com.example.border.agentos.app.session.SessionStore;
import com.example.border.agentos.bridge.ontology.OntologyContextAdapter;
import com.example.border.agentos.bridge.ontology.OntologyMcpAdapter;
import com.example.border.agentos.bridge.ontology.action.OntologyActionAdapter;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeContextRequest;
import com.example.border.agentos.spi.dto.BridgeContextResponse;
import com.example.border.agentos.spi.dto.BridgeMcpRequest;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.platform.security.sso.Session;
import com.example.border.platform.security.sso.SsoService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 控制器协议测试。
 *
 * <p>为什么用 WebMvcTest：本类的职责只有「路径 + 反序列化 + 委托 + 错误映射」，
 * 不需要启动数据库；真实链路由端到端测试覆盖。
 *
 * <p>为什么不 mock 过滤器：租户覆盖是本类新增的安全职责，
 * 用真实过滤器才能证明请求体中的 tenantId 不会进入下游。
 */
@WebMvcTest(BridgeController.class)
@Import({SecurityConfiguration.class, BridgeControllerTest.InMemorySessionStoreConfiguration.class})
class BridgeControllerTest {

  /**
   * 控制器测试不需要数据库，用内存实现装配端口。
   *
   * <p>为什么不直接 import {@code SessionStoreConfiguration}：它的默认实现依赖
   * {@code DataSource}，而 WebMvcTest 切片不装配数据源。
   */
  @org.springframework.boot.test.context.TestConfiguration
  static class InMemorySessionStoreConfiguration {
    @org.springframework.context.annotation.Bean
    SessionStore sessionStore() {
      return new com.example.border.agentos.app.session.InMemorySessionStore();
    }
  }

  private static final String SESSION_TOKEN = "test-session-token";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private SsoService ssoService;

  @Autowired
  private SessionStore sessionStore;

  @Autowired
  private com.example.border.platform.model.TenantRegistry tenantRegistry;

  @MockBean
  private OntologyContextAdapter contextAdapter;

  @MockBean
  private OntologyMcpAdapter mcpAdapter;

  @MockBean
  private OntologyActionAdapter actionAdapter;

  @BeforeEach
  void login() {
    Session session = ssoService.login("demo-user", SESSION_TOKEN);
    // 会话必须落到共享存储：过滤器只认存储，不再认进程内映射。
    sessionStore.save(new LoginSession(
        session.token(),
        session.userId(),
        session.workspaceId(),
        session.role(),
        session.provider(),
        tenantRegistry.tenantOfWorkspace(session.workspaceId()).value(),
        session.expiresAt()));
  }

  @Test
  @DisplayName("context 成功：返回 200 与映射后的字段")
  void contextReturns200() throws Exception {
    when(contextAdapter.build(any(BridgeContextRequest.class)))
        .thenReturn(new BridgeContextResponse(
            "ws-a", "ontology-v3", "2026-12-19T08:00:00Z",
            List.of("TASK_ANALYSIS"), List.of(), List.of(), List.of()));

    mockMvc.perform(post("/api/agentos/bridge/context")
            .header(SessionTenantFilter.SESSION_HEADER, SESSION_TOKEN)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"workspaceId\":\"ws-a\",\"task\":\"任务\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.workspaceId").value("ws-a"))
        .andExpect(jsonPath("$.modelVersion").value("ontology-v3"));
  }

  @Test
  @DisplayName("context：请求体自报的 tenantId 被丢弃，使用会话租户")
  void contextIgnoresClientSuppliedTenant() throws Exception {
    when(contextAdapter.build(any(BridgeContextRequest.class)))
        .thenReturn(new BridgeContextResponse(
            "ws-a", "ontology-v3", "2026-12-19T08:00:00Z",
            List.of(), List.of(), List.of(), List.of()));

    mockMvc.perform(post("/api/agentos/bridge/context")
            .header(SessionTenantFilter.SESSION_HEADER, SESSION_TOKEN)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"attacker-tenant\",\"workspaceId\":\"ws-a\",\"task\":\"任务\"}"))
        .andExpect(status().isOk());

    ArgumentCaptor<BridgeContextRequest> captor =
        ArgumentCaptor.forClass(BridgeContextRequest.class);
    verify(contextAdapter).build(captor.capture());
    org.assertj.core.api.Assertions.assertThat(captor.getValue().tenantId())
        .isEqualTo("tenant-a")
        .isNotEqualTo("attacker-tenant");
  }

  @Test
  @DisplayName("context 参数非法：返回 400 与错误码")
  void contextInvalidReturns400() throws Exception {
    when(contextAdapter.build(any(BridgeContextRequest.class)))
        .thenThrow(new BridgeException(AgentOsErrorCode.TASK_REQUIRED));

    mockMvc.perform(post("/api/agentos/bridge/context")
            .header(SessionTenantFilter.SESSION_HEADER, SESSION_TOKEN)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"workspaceId\":\"ws-a\",\"task\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TASK_REQUIRED"));
  }

  @Test
  @DisplayName("mcp 未知工具：返回 400 与 UNKNOWN_MCP_TOOL")
  void mcpUnknownToolReturns400() throws Exception {
    when(mcpAdapter.call(any(BridgeMcpRequest.class)))
        .thenThrow(new BridgeException(AgentOsErrorCode.UNKNOWN_MCP_TOOL, "未知 MCP 工具: x"));

    mockMvc.perform(post("/api/agentos/bridge/mcp")
            .header(SessionTenantFilter.SESSION_HEADER, SESSION_TOKEN)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"tool\":\"x\",\"arguments\":{}}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("UNKNOWN_MCP_TOOL"));
  }

  @Test
  @DisplayName("action 未授权：返回 403 与 UNAUTHORIZED")
  void actionUnauthorizedReturns403() throws Exception {
    when(actionAdapter.execute(any(BridgeActionRequest.class)))
        .thenThrow(new BridgeException(AgentOsErrorCode.UNAUTHORIZED));

    mockMvc.perform(post("/api/agentos/bridge/action")
            .header(SessionTenantFilter.SESSION_HEADER, SESSION_TOKEN)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"actionId\":\"ChangeLevel\","
                + "\"idempotencyKey\":\"k-1\",\"parameters\":{}}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  @DisplayName("缺少会话令牌：返回 401，且不进入业务逻辑")
  void missingSessionReturns401() throws Exception {
    mockMvc.perform(post("/api/agentos/bridge/context")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"workspaceId\":\"ws-a\",\"task\":\"任务\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

    verify(contextAdapter, org.mockito.Mockito.never()).build(any());
  }

  @Test
  @DisplayName("无效会话令牌：返回 401")
  void invalidSessionReturns401() throws Exception {
    mockMvc.perform(post("/api/agentos/bridge/context")
            .header(SessionTenantFilter.SESSION_HEADER, "not-a-real-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"tenantId\":\"t-1\",\"workspaceId\":\"ws-a\",\"task\":\"任务\"}"))
        .andExpect(status().isUnauthorized());
  }
}
