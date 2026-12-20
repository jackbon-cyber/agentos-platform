// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\AuditControllerTest.java
package com.example.border.agentos.app.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.itaudio.agentplatform.spi.governance.AuditAction;
import io.github.itaudio.agentplatform.spi.governance.AuditEvent;
import io.github.itaudio.agentplatform.spi.governance.AuditResult;
import io.github.itaudio.agentplatform.spi.governance.store.AuditEventStore;
import java.time.Instant;
import java.util.ArrayList;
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
 * 审计检索端点测试。
 *
 * <p>为什么用内存替身：这里只验证路由、参数绑定与状态码，
 * 行级安全由存储测试覆盖。
 */
@WebMvcTest(AuditController.class)
@Import(AuditControllerTest.StoreConfiguration.class)
class AuditControllerTest {

  /** 记录查询参数的替身，用于断言过滤条件被传递。 */
  static final class RecordingAuditStore implements AuditEventStore {
    final List<AuditEvent> events = new ArrayList<>();
    AuditAction lastAction;
    String lastTarget;
    Instant lastFrom;

    @Override
    public void append(AuditEvent event) {
      events.add(event);
    }

    @Override
    public List<AuditEvent> search(String actor, String target, AuditAction action,
        Instant from, Instant to) {
      lastAction = action;
      lastTarget = target;
      lastFrom = from;
      return events.stream()
          .filter(event -> action == null || event.action() == action)
          .toList();
    }

    @Override
    public long count() {
      return events.size();
    }
  }

  @TestConfiguration
  static class StoreConfiguration {
    @Bean
    AuditEventStore auditEventStore() {
      return new RecordingAuditStore();
    }
  }

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private AuditEventStore store;

  @BeforeEach
  void seed() {
    // Spring 上下文在同一测试类的用例间复用，替身必须显式清空，
    // 否则前一个用例的数据会让计数断言失真。
    RecordingAuditStore recording = (RecordingAuditStore) store;
    recording.events.clear();
    store.append(new AuditEvent("tenant-a", "user-1", AuditAction.TOOL_INVOKED,
        "target-1", AuditResult.SUCCESS, "d1", Instant.now()));
    store.append(new AuditEvent("tenant-a", "user-1", AuditAction.PERMISSION_DENIED,
        "target-2", AuditResult.DENIED, "d2", Instant.now()));
  }

  @Test
  @DisplayName("无过滤条件：返回全部")
  void returnsAllWithoutFilters() throws Exception {
    mockMvc.perform(get("/api/agentos/audit/events"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));
  }

  @Test
  @DisplayName("按动作过滤：只返回该动作")
  void filtersByAction() throws Exception {
    mockMvc.perform(get("/api/agentos/audit/events").param("action", "PERMISSION_DENIED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].action").value("PERMISSION_DENIED"));
  }

  @Test
  @DisplayName("非法动作：返回 400")
  void invalidActionReturns400() throws Exception {
    mockMvc.perform(get("/api/agentos/audit/events").param("action", "NOT_AN_ACTION"))
        .andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("时间与目标参数被传递到存储")
  void passesFiltersToStore() throws Exception {
    mockMvc.perform(get("/api/agentos/audit/events")
            .param("target", "target-1")
            .param("from", "2026-01-01T00:00:00Z"))
        .andExpect(status().isOk());

    RecordingAuditStore recording = (RecordingAuditStore) store;
    assertThat(recording.lastTarget).isEqualTo("target-1");
    assertThat(recording.lastFrom).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
  }
}
