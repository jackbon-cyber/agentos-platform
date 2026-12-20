// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\config\AuditConfigurationTest.java
package com.example.border.agentos.app.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.TenantContext;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * 审计装配参数校验测试。
 *
 * <p>为什么单独测：负数的保留天数会在运行期造成「数据刚写入就被视为过期」，
 * 必须在启动阶段就失败。
 */
class AuditConfigurationTest {

  private final DataSource dataSource = Mockito.mock(DataSource.class);
  private final TenantContext tenantContext = new TenantContext();

  @Test
  @DisplayName("负数保留天数：启动失败并指明参数")
  void negativeRetentionFails() {
    AuditConfiguration configuration = new AuditConfiguration();

    assertThatThrownBy(() -> configuration.auditEventStore(dataSource, tenantContext, -1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("retention-days");
  }

  @Test
  @DisplayName("合法保留天数：返回存储实例")
  void validRetentionCreatesStore() {
    assertThat(new AuditConfiguration().auditEventStore(dataSource, tenantContext, 365))
        .isNotNull();
  }
}
