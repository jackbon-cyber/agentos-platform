// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\ActionGovernanceController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.bridge.ontology.action.OntologyActionAdapter;
import com.example.border.agentos.bridge.ontology.action.PostconditionRuleRegistry;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.spi.dto.BridgeActionRequest;
import com.example.border.agentos.spi.dto.BridgeActionResponse;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import com.example.border.platform.action.ApprovalTicket;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 动作治理接口：回查规则读写与补偿记录查询。
 *
 * <p>为什么规则用 PUT 而不是 POST：一个动作只有一条规则（唯一约束），
 * PUT 表达「把这个动作的规则设成这个」，重复调用结果相同。
 *
 * <p>为什么租户来自请求属性：租户必须由已认证会话决定；
 * 采信请求体里的租户等于让调用方自己选数据边界。
 */
@RestController
@RequestMapping("/api/agentos/action-governance")
public class ActionGovernanceController {

  private final PostconditionRuleRegistry ruleRegistry;
  private final OntologyActionAdapter actionAdapter;

  /**
   * 构造控制器。
   *
   * @param ruleRegistry 规则存储
   * @param actionAdapter Action 适配器（审批执行链委托对象）
   */
  public ActionGovernanceController(
      PostconditionRuleRegistry ruleRegistry, OntologyActionAdapter actionAdapter) {
    this.ruleRegistry = ruleRegistry;
    this.actionAdapter = actionAdapter;
  }

  /**
   * 列出当前租户的回查规则。
   *
   * @param servletRequest 当前请求
   * @return 规则列表
   */
  @GetMapping("/postconditions")
  public ResponseEntity<List<PostconditionRule>> list(HttpServletRequest servletRequest) {
    return ResponseEntity.ok(ruleRegistry.list(authenticatedTenant(servletRequest)));
  }

  /**
   * 新增或更新一个动作的回查规则。
   *
   * @param actionId 动作标识
   * @param rule 规则
   * @param servletRequest 当前请求
   * @return 保存后的规则
   */
  @PutMapping("/postconditions/{actionId}")
  public ResponseEntity<PostconditionRule> save(
      @PathVariable String actionId,
      @RequestBody PostconditionRuleRequest rule,
      HttpServletRequest servletRequest) {
    PostconditionRule normalized =
        new PostconditionRule(
            actionId,
            rule.stateKey(),
            rule.expectedValue(),
            rule.requirePresent(),
            rule.compensationAction());
    ruleRegistry.save(authenticatedTenant(servletRequest), normalized);
    return ResponseEntity.ok(normalized);
  }

  /**
   * 删除一个动作的回查规则。
   *
   * @param actionId 动作标识
   * @param servletRequest 当前请求
   * @return 空响应；未找到时 404
   */
  @DeleteMapping("/postconditions/{actionId}")
  public ResponseEntity<Void> delete(
      @PathVariable String actionId, HttpServletRequest servletRequest) {
    int deleted = ruleRegistry.delete(authenticatedTenant(servletRequest), actionId);
    return deleted == 0 ? ResponseEntity.notFound().build() : ResponseEntity.noContent().build();
  }

  /**
   * 列出待审审批单（远程实现先同步远端账本，含跨重启的待审单）。
   *
   * @param servletRequest 当前请求
   * @return 待审列表
   */
  @GetMapping("/approvals")
  public ResponseEntity<List<ApprovalTicket>> listApprovals(HttpServletRequest servletRequest) {
    authenticatedTenant(servletRequest);
    return ResponseEntity.ok(actionAdapter.pendingApprovals());
  }

  /**
   * 批准并执行：审批人取自会话操作者，不采信请求体。
   *
   * @param approvalId 审批单 id
   * @param body 动作请求
   * @param servletRequest 当前请求
   * @return 执行响应
   */
  @PostMapping("/approvals/{approvalId}/execute")
  public ResponseEntity<BridgeActionResponse> executeApproved(
      @PathVariable String approvalId,
      @RequestBody(required = false) ApprovalExecuteRequest body,
      HttpServletRequest servletRequest) {
    String tenant = authenticatedTenant(servletRequest);
    if (body == null || body.actionId() == null || body.actionId().isBlank()) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "actionId 不能为空");
    }
    BridgeActionRequest request = new BridgeActionRequest(
        tenant, body.actionId(), body.idempotencyKey(), body.parameters());
    return ResponseEntity.ok(
        actionAdapter.executeApproved(request, approvalId, authenticatedOperator(servletRequest)));
  }

  /**
   * 拒绝待审单：只改审批状态（含远端账本），不产生任何执行副作用。
   *
   * @param approvalId 审批单 id
   * @param body 拒绝理由
   * @param servletRequest 当前请求
   * @return 拒绝后的审批单
   */
  @PostMapping("/approvals/{approvalId}/reject")
  public ResponseEntity<ApprovalTicket> rejectApproval(
      @PathVariable String approvalId,
      @RequestBody(required = false) ApprovalRejectRequest body,
      HttpServletRequest servletRequest) {
    authenticatedTenant(servletRequest);
    String reason = body == null ? null : body.reason();
    return ResponseEntity.ok(actionAdapter.rejectApproval(
        approvalId, authenticatedOperator(servletRequest), reason));
  }

  private String authenticatedOperator(HttpServletRequest request) {
    Object operator = request.getAttribute(SessionTenantFilter.OPERATOR_ATTRIBUTE);
    if (operator == null || operator.toString().isBlank()) {
      throw new BridgeException(AgentOsErrorCode.UNAUTHORIZED, "请求缺少已认证操作者");
    }
    return operator.toString();
  }

  private String authenticatedTenant(HttpServletRequest request) {
    Object tenant = request.getAttribute(SessionTenantFilter.TENANT_ATTRIBUTE);
    if (tenant == null) {
      // 过滤器未放行时会先行拒绝；走到这里说明请求没有可信租户。
      // 必须拒绝而不是回退到某个默认租户：那等于让调用方越过租户边界。
      throw new BridgeException(AgentOsErrorCode.UNAUTHORIZED, "请求缺少已认证租户");
    }
    return tenant.toString();
  }
}

