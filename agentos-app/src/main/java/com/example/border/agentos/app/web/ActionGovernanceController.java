// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\ActionGovernanceController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.bridge.ontology.action.PostconditionRuleRegistry;
import com.example.border.agentos.app.security.SessionTenantFilter;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

  /**
   * 构造控制器。
   *
   * @param ruleRegistry 规则存储
   */
  public ActionGovernanceController(PostconditionRuleRegistry ruleRegistry) {
    this.ruleRegistry = ruleRegistry;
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

