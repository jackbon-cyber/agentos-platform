// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\AuditController.java
package com.example.border.agentos.app.web;

import io.github.itaudio.agentplatform.spi.governance.AuditAction;
import io.github.itaudio.agentplatform.spi.governance.AuditEvent;
import io.github.itaudio.agentplatform.spi.governance.store.AuditEventStore;
import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计检索接口。
 *
 * <p>为什么只有读取端点：可修改或删除的审计记录在审计意义上不可信。
 *
 * <p>为什么动作是枚举而不是字符串：非法动作应当明确报错（400），
 * 而不是静默返回空结果让人以为「没有记录」。
 */
@RestController
@RequestMapping("/api/agentos/audit")
public class AuditController {

  private final AuditEventStore auditEventStore;

  /**
   * 构造控制器。
   *
   * @param auditEventStore 审计存储
   */
  public AuditController(AuditEventStore auditEventStore) {
    this.auditEventStore = auditEventStore;
  }

  /**
   * 检索审计事件。
   *
   * @param action 动作，可空
   * @param target 目标，可空
   * @param from 起始时间，可空
   * @param to 结束时间，可空
   * @return 事件列表（按时间倒序）
   */
  @GetMapping("/events")
  public ResponseEntity<List<AuditEvent>> events(
      @RequestParam(required = false) AuditAction action,
      @RequestParam(required = false) String target,
      @RequestParam(required = false)
      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false)
      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    return ResponseEntity.ok(auditEventStore.search(null, target, action, from, to));
  }
}
