// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\AuditConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.app.persistence.JdbcAuditEventStore;
import com.example.border.platform.model.TenantContext;
import io.github.itaudio.agentplatform.spi.governance.store.AuditEventStore;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 审计装配。
 *
 * <p>为什么暴露为上游的 {@link AuditEventStore}：
 * 消费方（控制器、治理记录器）依赖契约而不是具体存储实现，
 * 后续替换存储不必改调用方。
 */
@Configuration
public class AuditConfiguration {

  /**
   * 持久化审计存储。
   *
   * @param dataSource 数据源
   * @param tenantContext 请求级租户上下文
   * @param retentionDays 保留天数，必须为非负
   * @return 审计存储
   */
  @Bean
  public AuditEventStore auditEventStore(
      DataSource dataSource,
      TenantContext tenantContext,
      @Value("${agentos.audit.retention-days:365}") int retentionDays) {
    if (retentionDays < 0) {
      throw new IllegalArgumentException(
          "agentos.audit.retention-days 不能为负数，当前: " + retentionDays);
    }
    return new JdbcAuditEventStore(dataSource, tenantContext);
  }
}
