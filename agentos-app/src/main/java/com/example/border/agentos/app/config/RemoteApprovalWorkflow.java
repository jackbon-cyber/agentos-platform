// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\RemoteApprovalWorkflow.java
package com.example.border.agentos.app.config;

import com.example.border.platform.action.ApprovalTicket;
import com.example.border.platform.action.ApprovalWorkflow;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 远程审批工作流：把审批单状态托管到 data-agent 的补丁审批账本。
 *
 * <p>为什么继承 {@link ApprovalWorkflow} 而不是修改 {@code ActionEngine}：
 * 引擎构造参数是 {@code ApprovalWorkflow} 类型，用子类替换装配 Bean 即可接入远程账本，
 * 核心引擎与校验链一行不动；没有配置远端地址时仍退回内存实现。
 *
 * <p>为什么审批动作走显式 HTTP 协议而不是跨仓 Maven 依赖：
 * 两个服务独立发版，HTTP 契约是唯一稳定的跨仓边界；远端不可用必须抛异常，
 * 绝不把「审批服务挂了」误判成「审批未通过」。
 */
public final class RemoteApprovalWorkflow extends ApprovalWorkflow {

  /** 默认租户（与 data-agent TenantAuth 的单令牌回退身份一致）。 */
  private static final String DEFAULT_TENANT = "default";

  /** 默认请求超时。 */
  public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

  /** 审批单前缀，用于区分远端账本与本地内存审批单。 */
  public static final String TICKET_PREFIX = "remote-approval-";

  /** 远端审批动作：提交待审补丁。 */
  private static final String ACTION_SUBMIT = "submit";

  /** 远端审批动作：批准。 */
  private static final String ACTION_APPROVE = "approve";

  /** 远端审批动作：拒绝。 */
  private static final String ACTION_REJECT = "reject";

  /** 远端审批动作：撤销。 */
  private static final String ACTION_REVOKE = "revoke";

  /** 默认失败类别。 */
  private static final String DEFAULT_CATEGORY = "gate";

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final URI baseUri;
  private final String bearerToken;
  private final String tenant;
  private final String category;
  private final Duration timeout;
  private final HttpClient httpClient;
  private final Map<String, ApprovalTicket> tickets = new LinkedHashMap<>();

  /**
   * 构造远程审批工作流。
   *
   * @param baseUri data-agent 基址，如 {@code https://data-agent.internal}
   * @param bearerToken 访问令牌；不可为空
   * @param tenant data-agent 中的租户标识；为空时使用默认租户
   * @param category 补丁失败类别；为空时使用默认类别
   * @param timeout 单次请求超时
   */
  public RemoteApprovalWorkflow(
      URI baseUri, String bearerToken, String tenant, String category, Duration timeout) {
    if (baseUri == null || bearerToken == null || bearerToken.isBlank()) {
      throw new IllegalArgumentException("远程审批基址与令牌均不能为空");
    }
    this.baseUri = baseUri;
    this.bearerToken = bearerToken;
    this.tenant = tenant == null || tenant.isBlank() ? DEFAULT_TENANT : tenant.trim();
    this.category = category == null || category.isBlank() ? DEFAULT_CATEGORY : category.trim();
    this.timeout = timeout == null ? DEFAULT_TIMEOUT : timeout;
    this.httpClient = HttpClient.newBuilder().connectTimeout(this.timeout).build();
  }

  /**
   * 为动作创建待审审批单，并同步提交到远端账本。
   *
   * <p>远端提交使用动作标识作为幂等键的一部分，重复创建不会产生重复待审单。
   *
   * @param actionId 动作标识
   * @return 审批单 id
   * @throws IllegalStateException 远端不可用时抛出，不允许静默降级为「已批准」
   */
  @Override
  public String create(String actionId) {
    if (actionId == null || actionId.isBlank()) {
      throw new IllegalArgumentException("动作标识不能为空");
    }
    String ticketId = TICKET_PREFIX + actionId;
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("outcomeId", actionId);
    body.put("category", category);
    body.put("description", "AgentOS 高风险动作待审：" + actionId);
    JsonNode response = exchange("/api/platform/approvals", ACTION_SUBMIT, body);
    String key = response.path("key").asText("");
    if (key.isEmpty()) {
      throw new IllegalStateException("远端审批账本未返回幂等键");
    }
    tickets.put(ticketId, new ApprovalTicket(ticketId, actionId, null, false, null));
    return ticketId;
  }

  /**
   * 批准审批单，并同步远端账本。
   *
   * @param id 审批单 id
   * @param approver 审批人；不可为空
   * @throws IllegalStateException 远端不可用或状态不允许时抛出
   */
  @Override
  public void approve(String id, String approver) {
    ApprovalTicket current = require(id);
    Map<String, Object> body = decisionBody(current, ACTION_APPROVE, approver, "");
    exchange("/api/platform/approvals/decision", ACTION_APPROVE, body);
    tickets.put(id, new ApprovalTicket(id, current.actionId(), approver, true, current.reason()));
  }

  /**
   * 拒绝审批单，并同步远端账本。
   *
   * @param id 审批单 id
   * @param approver 审批人；不可为空
   * @param reason 拒绝理由；不可为空
   * @throws IllegalStateException 远端不可用或状态不允许时抛出
   */
  @Override
  public void reject(String id, String approver, String reason) {
    ApprovalTicket current = require(id);
    Map<String, Object> body = decisionBody(current, ACTION_REJECT, approver, reason);
    exchange("/api/platform/approvals/decision", ACTION_REJECT, body);
    tickets.put(id, new ApprovalTicket(id, current.actionId(), approver, false, reason));
  }

  /**
   * 查询审批单是否已通过；当远端账本已批准时以远端为准。
   *
   * <p>为什么必须先查远端：进程重启会丢失本地 tickets 缓存，
   * 但远端账本的批准记录仍在；只信内存会把已批准动作重新拖回等待审批。
   */
  @Override
  public boolean isApproved(String id) {
    ApprovalTicket current = require(id);
    JsonNode records = exchange("/api/platform/approvals", "GET", Map.of());
    String expectedKey = expectedKey(current.actionId());
    for (JsonNode record : records.path("records")) {
      if (expectedKey.equals(record.path("key").asText())
          && "APPROVED".equals(record.path("status").asText())) {
        return true;
      }
    }
    return current.approved();
  }

  @Override
  public int pendingCount() {
    return (int) tickets.values().stream().filter(ticket -> !ticket.approved()).count();
  }

  @Override
  public List<String> pending() {
    return tickets.values().stream()
        .filter(ticket -> !ticket.approved())
        .map(ApprovalTicket::id)
        .toList();
  }

  private Map<String, Object> decisionBody(
      ApprovalTicket ticket, String action, String approver, String reason) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("outcomeId", ticket.actionId());
    body.put("category", category);
    body.put("action", action);
    if (approver != null && !approver.isBlank()) {
      body.put("reviewer", approver);
    }
    if (reason != null && !reason.isBlank()) {
      body.put("reason", reason);
    }
    return body;
  }

  private String expectedKey(String actionId) {
    return tenant + ":" + actionId + ":" + category;
  }

  private ApprovalTicket require(String id) {
    ApprovalTicket ticket = tickets.get(id);
    if (ticket == null) {
      throw new IllegalArgumentException("审批单不存在: " + id);
    }
    return ticket;
  }

  private JsonNode exchange(String path, String action, Map<String, Object> body) {
    String endpoint = baseUri.toString().replaceAll("/$", "") + path;
    try {
      HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(endpoint))
          .timeout(timeout)
          .header("Authorization", "Bearer " + bearerToken)
          .header("Content-Type", "application/json");
      if ("GET".equals(action)) {
        builder.GET();
      } else {
        builder.POST(HttpRequest.BodyPublishers.ofString(
            MAPPER.writeValueAsString(body), StandardCharsets.UTF_8));
      }
      HttpResponse<String> response = httpClient.send(
          builder.build(), HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new IllegalStateException(
            "远端审批服务返回 " + response.statusCode() + ": " + response.body());
      }
      return MAPPER.readTree(response.body());
    } catch (IOException exception) {
      throw new IllegalStateException("远端审批服务不可用: " + exception.getMessage(), exception);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("远端审批调用被中断", exception);
    }
  }
}
