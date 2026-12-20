// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\release\ReleaseAuditRecorder.java
package com.example.border.agentos.app.release;

import com.example.border.agentos.spi.release.ReleaseRecord;
import com.example.border.platform.model.TenantContext;
import io.github.itaudio.agentplatform.spi.governance.AuditAction;
import io.github.itaudio.agentplatform.spi.governance.AuditEvent;
import io.github.itaudio.agentplatform.spi.governance.AuditResult;
import io.github.itaudio.agentplatform.spi.governance.store.AuditEventStore;
import java.util.function.Consumer;

/**
 * 把发布与回滚写入审计。
 *
 * <p>为什么发布也要审计：制品发布直接改变生产行为，
 * 「谁在何时把哪个版本推到哪个环境」是事后追责的唯一依据。
 */
public final class ReleaseAuditRecorder implements Consumer<ReleaseRecord> {

  private final AuditEventStore auditEventStore;
  private final TenantContext tenantContext;

  /**
   * 构造记录器。
   *
   * @param auditEventStore 审计存储
   * @param tenantContext 请求级租户上下文
   */
  public ReleaseAuditRecorder(AuditEventStore auditEventStore, TenantContext tenantContext) {
    if (auditEventStore == null || tenantContext == null) {
      throw new IllegalArgumentException("审计存储与租户上下文不能为空");
    }
    this.auditEventStore = auditEventStore;
    this.tenantContext = tenantContext;
  }

  @Override
  public void accept(ReleaseRecord record) {
    // 上游审计动作是固定枚举：发布用 AGENT_PUBLISHED，回滚用 AGENT_ROLLED_BACK。
    AuditAction action =
        record.rollback() ? AuditAction.AGENT_ROLLED_BACK : AuditAction.AGENT_PUBLISHED;
    String detail =
        "artifact=" + record.artifactId() + " version=" + record.version()
            + " environment=" + record.environment() + " canary=" + record.canaryPercent();
    auditEventStore.append(
        new AuditEvent(
            currentTenant(),
            record.operator(),
            action,
            record.artifactId(),
            AuditResult.SUCCESS,
            detail,
            record.releasedAt()));
  }

  private String currentTenant() {
    return tenantContext
        .current()
        .map(tenant -> tenant.value())
        .orElseThrow(() -> new IllegalStateException("写入发布审计必须处于租户上下文内"));
  }
}
