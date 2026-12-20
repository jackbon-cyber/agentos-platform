// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\ReleaseConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.app.persistence.JdbcReleaseRepository;
import com.example.border.agentos.app.release.ReleaseAuditRecorder;
import com.example.border.agentos.release.ReleaseRepository;
import com.example.border.agentos.release.ReleaseService;
import com.example.border.platform.model.TenantContext;
import io.github.itaudio.agentplatform.spi.governance.store.AuditEventStore;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 发布中心装配。
 *
 * <p>为什么在这里只声明两个 Bean：发布规则属于 release-center 模块，
 * 应用层只负责把它与数据库、租户上下文接起来，不重复实现规则。
 */
@Configuration
public class ReleaseConfiguration {

  /**
   * 发布存储。
   *
   * @param dataSource 数据源
   * @param tenantContext 请求级租户上下文
   * @return 存储端口实现
   */
  @Bean
  public ReleaseRepository releaseRepository(DataSource dataSource, TenantContext tenantContext) {
    return new JdbcReleaseRepository(dataSource, tenantContext);
  }

  /**
   * 发布审计记录器。
   *
   * @param auditEventStore 审计存储
   * @param tenantContext 请求级租户上下文
   * @return 记录器
   */
  @Bean
  public ReleaseAuditRecorder releaseAuditRecorder(
      AuditEventStore auditEventStore, TenantContext tenantContext) {
    return new ReleaseAuditRecorder(auditEventStore, tenantContext);
  }

  /**
   * 发布服务。
   *
   * <p>操作者随请求变化，因此每次请求创建；见 {@code ReleaseController}。
   *
   * @param repository 存储端口
   * @param operator 当前操作者
   * @return 发布服务
   */
  public ReleaseService releaseService(ReleaseRepository repository, String operator) {
    return new ReleaseService(repository, operator);
  }
}
