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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
 *
 * <p>为什么以远端账本为权威并在本地缺单时重建：本地 tickets 只是缓存，
 * 进程重启后缓存为空但远端记录仍在。若只信缓存，{@code isApproved} 会抛
 * 「审批单不存在」且待审列表丢失跨重启的单。故每次查询前先同步远端状态；
 * 同步失败（远端不可用）直接抛错，保持 fail-closed。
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

  /** 远端账本状态：已批准。 */
  private static final String STATUS_APPROVED = "APPROVED";

  /** 远端账本状态：已拒绝。 */
  private static final String STATUS_REJECTED = "REJECTED";

  /** 远端账本状态：已撤销。 */
  private static final String STATUS_REVOKED = "REVOKED";

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final URI baseUri;
  private final String bearerToken;
  private final String tenant;
  private final String category;
  private final Duration timeout;
  private final HttpClient httpClient;
  private final Map<String, ApprovalTicket> tickets = new LinkedHashMap<>();
  /**
   * 已拒绝/已撤销的审批单 id。
   *
   * <p>为什么单独标记：{@code ApprovalTicket.approved=false} 同时表示「待审」
   * 与「已拒绝」，不区分则拒绝后的单会重新出现在待审列表里，造成重复审批。
   */
  private final Set<String> rejectedIds = new LinkedHashSet<>();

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
    // 显式禁用系统代理选择器：本机/容器内审批服务端通常为内网或 localhost 地址，
    // 若 JVM 系统属性 http.proxyHost 把回环请求绕到外部代理会连接超时而误报远端不可用。
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(this.timeout)
        .proxy(java.net.ProxySelector.of(null))
        .build();
  }

  /**
   * 为动作创建待审审批单，并同步提交到远端账本。
   *
   * <p>远端提交使用动作标识作为幂等键的一部分，重复创建不会产生重复待审单；
   * 若该动作此前已被批准，远端返回的既有记录状态会直接反映到本地单上，
   * 不会把已批准单降级为待审。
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
    String status = response.path("status").asText("");
    boolean approved = STATUS_APPROVED.equals(status);
    tickets.put(ticketId, new ApprovalTicket(ticketId, actionId, null, approved, null));
    if (STATUS_REJECTED.equals(status) || STATUS_REVOKED.equals(status)) {
      rejectedIds.add(ticketId);
    } else {
      rejectedIds.remove(ticketId);
    }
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
    if (approver == null || approver.isBlank()) {
      throw new IllegalArgumentException("审批人不能为空");
    }
    ApprovalTicket current = requireSynced(id);
    Map<String, Object> body = decisionBody(current, ACTION_APPROVE, approver, "");
    exchange("/api/platform/approvals/decision", ACTION_APPROVE, body);
    tickets.put(id, new ApprovalTicket(id, current.actionId(), approver, true, current.reason()));
    rejectedIds.remove(id);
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
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("拒绝理由不能为空");
    }
    ApprovalTicket current = requireSynced(id);
    Map<String, Object> body = decisionBody(current, ACTION_REJECT, approver, reason);
    exchange("/api/platform/approvals/decision", ACTION_REJECT, body);
    tickets.put(id, new ApprovalTicket(id, current.actionId(), approver, false, reason));
    rejectedIds.add(id);
  }

  /**
   * 查询审批单是否已通过；以远端账本状态为准，本地缺单时先从远端重建。
   *
   * @param id 审批单 id
   * @return 已批准返回 {@code true}
   * @throws IllegalArgumentException 远端与本地均查不到该单
   * @throws IllegalStateException 远端不可用（fail-closed，不误判为未通过）
   */
  @Override
  public boolean isApproved(String id) {
    return requireSynced(id).approved();
  }

  /**
   * 查询审批单详情：先同步远端再返回，本地缺单时从远端账本重建。
   *
   * @param id 审批单 id
   * @return 审批单
   */
  @Override
  public ApprovalTicket ticket(String id) {
    return requireSynced(id);
  }

  /** 待审批单数量（先同步远端账本，含跨重启的待审单）。 */
  @Override
  public int pendingCount() {
    return pending().size();
  }

  /**
   * 待审批单 id 列表：先同步远端账本，故包含本进程未创建、重启前创建的待审单；
   * 已拒绝/已撤销的单不在列表内。
   */
  @Override
  public List<String> pending() {
    syncRemote();
    List<String> result = new ArrayList<>();
    for (ApprovalTicket ticket : tickets.values()) {
      if (!ticket.approved() && !rejectedIds.contains(ticket.id())) {
        result.add(ticket.id());
      }
    }
    return result;
  }

  /** 待审批单详情列表（供治理端点展示，语义与 {@link #pending()} 一致）。 */
  @Override
  public List<ApprovalTicket> pendingTickets() {
    syncRemote();
    List<ApprovalTicket> result = new ArrayList<>();
    for (ApprovalTicket ticket : tickets.values()) {
      if (!ticket.approved() && !rejectedIds.contains(ticket.id())) {
        result.add(ticket);
      }
    }
    return result;
  }

  /**
   * 从远端账本拉取本类别的记录并重建本地 tickets。
   *
   * <p>幂等键结构为 {@code tenant:outcomeId:category}；只认领本租户、本类别的
   * 记录，避免把同一账本里其他类别（如反馈回流的 metric 补丁）误认成本地审批单。
   * 远端不可用时 {@link #exchange} 抛 {@link IllegalStateException}，本方法不吞异常。
   */
  private synchronized void syncRemote() {
    JsonNode records = exchange("/api/platform/approvals", "GET", Map.of());
    for (JsonNode record : records.path("records")) {
      String key = record.path("key").asText("");
      String actionId = actionIdOf(key);
      if (actionId == null) {
        continue;
      }
      String status = record.path("status").asText("");
      String ticketId = TICKET_PREFIX + actionId;
      String reviewer = record.path("reviewer").asText("");
      String reason = record.path("reason").asText("");
      boolean approved = STATUS_APPROVED.equals(status);
      tickets.put(ticketId, new ApprovalTicket(
          ticketId, actionId, reviewer.isEmpty() ? null : reviewer, approved,
          reason.isEmpty() ? null : reason));
      if (STATUS_REJECTED.equals(status) || STATUS_REVOKED.equals(status)) {
        rejectedIds.add(ticketId);
      } else {
        rejectedIds.remove(ticketId);
      }
    }
  }

  /** 从幂等键解析动作标识；不属于本租户/类别的记录返回 {@code null}。 */
  private String actionIdOf(String key) {
    String prefix = tenant + ":";
    String suffix = ":" + category;
    if (!key.startsWith(prefix) || !key.endsWith(suffix)
        || key.length() <= prefix.length() + suffix.length()) {
      return null;
    }
    return key.substring(prefix.length(), key.length() - suffix.length());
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

  private ApprovalTicket requireSynced(String id) {
    ApprovalTicket cached = tickets.get(id);
    if (cached == null) {
      // 本地缺单常见于进程重启：先从远端账本重建再判定，而不是直接抛不存在。
      syncRemote();
      cached = tickets.get(id);
    }
    if (cached == null) {
      throw new IllegalArgumentException("审批单不存在: " + id);
    }
    return cached;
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
