// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\ActionGovernanceControllerTest.java
package com.example.border.agentos.app.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.border.agentos.bridge.ontology.action.PostconditionRuleRegistry;
import com.example.border.agentos.spi.postcondition.PostconditionRule;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 动作治理端点测试。
 *
 * <p>为什么用内存替身：这里只验证路由、参数绑定与状态码映射；
 * 租户隔离与补偿幂等由存储测试覆盖。
 */
@WebMvcTest(ActionGovernanceController.class)
@Import(ActionGovernanceControllerTest.RegistryConfiguration.class)
class ActionGovernanceControllerTest {

  /** 内存替身：保留唯一性语义（同动作覆盖）。 */
  static final class InMemoryRuleRegistry implements PostconditionRuleRegistry {
    final List<PostconditionRule> rules = new ArrayList<>();

    @Override
    public Optional<PostconditionRule> find(String tenantId, String actionId) {
      return rules.stream().filter(rule -> rule.actionId().equals(actionId)).findFirst();
    }

    @Override
    public List<PostconditionRule> list(String tenantId) {
      return List.copyOf(rules);
    }

    @Override
    public void save(String tenantId, PostconditionRule rule) {
      rules.removeIf(existing -> existing.actionId().equals(rule.actionId()));
      rules.add(rule);
    }

    @Override
    public int delete(String tenantId, String actionId) {
      boolean removed = rules.removeIf(rule -> rule.actionId().equals(actionId));
      return removed ? 1 : 0;
    }
  }

  @TestConfiguration
  static class RegistryConfiguration {
    @Bean
    PostconditionRuleRegistry postconditionRuleRegistry() {
      return new InMemoryRuleRegistry();
    }
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private PostconditionRuleRegistry ruleRegistry;

  @BeforeEach
  void seed() {
    ((InMemoryRuleRegistry) ruleRegistry).rules.clear();
  }

  @Test
  @DisplayName("未认证：缺少可信租户时返回 403，而不是回退到默认租户")
  void unauthenticatedRejected() throws Exception {
    // 为什么断言 403 而不是 500：缺少租户是调用方问题，不是服务器故障。
    mockMvc
        .perform(get("/api/agentos/action-governance/postconditions"))
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("PUT 保存规则后 GET 可读，且 actionId 以路径为准")
  void saveThenList() throws Exception {
    mockMvc
        .perform(
            put("/api/agentos/action-governance/postconditions/ChangeLevel")
                .requestAttr("agentos.resolvedTenant", "tenant-a")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"stateKey\":\"customer:C001:level\","
                        + "\"expectedValue\":\"VIP\",\"requirePresent\":true,"
                        + "\"compensationAction\":\"RevertLevel\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.actionId").value("ChangeLevel"))
        .andExpect(jsonPath("$.expectedValue").value("VIP"));

    mockMvc
        .perform(
            get("/api/agentos/action-governance/postconditions")
                .requestAttr("agentos.resolvedTenant", "tenant-a"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].actionId").value("ChangeLevel"))
        .andExpect(jsonPath("$[0].stateKey").value("customer:C001:level"));
  }

  @Test
  @DisplayName("重复 PUT 覆盖而不是新增")
  void putOverwrites() throws Exception {
    save("VIP");
    save("SVIP");

    mockMvc
        .perform(
            get("/api/agentos/action-governance/postconditions")
                .requestAttr("agentos.resolvedTenant", "tenant-a"))
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].expectedValue").value("SVIP"));
  }

  @Test
  @DisplayName("DELETE：存在时 204，再次删除 404")
  void deleteReturnsNoContentThenNotFound() throws Exception {
    save("VIP");

    mockMvc
        .perform(
            delete("/api/agentos/action-governance/postconditions/ChangeLevel")
                .requestAttr("agentos.resolvedTenant", "tenant-a"))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            delete("/api/agentos/action-governance/postconditions/ChangeLevel")
                .requestAttr("agentos.resolvedTenant", "tenant-a"))
        .andExpect(status().isNotFound());
  }

  private void save(String expected) throws Exception {
    mockMvc.perform(
        put("/api/agentos/action-governance/postconditions/ChangeLevel")
            .requestAttr("agentos.resolvedTenant", "tenant-a")
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"stateKey\":\"customer:C001:level\",\"expectedValue\":\""
                    + expected
                    + "\",\"requirePresent\":true}"));
  }
}
