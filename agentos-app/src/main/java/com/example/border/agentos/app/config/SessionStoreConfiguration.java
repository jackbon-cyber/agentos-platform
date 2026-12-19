// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\SessionStoreConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.app.session.InMemorySessionStore;
import com.example.border.agentos.app.session.JdbcSessionStore;
import com.example.border.agentos.app.session.SessionStore;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 会话存储装配。
 *
 * <p>为什么默认是数据库实现：内存实现多副本时会让「登出」只在当前实例生效，
 * 而这个问题只在上线后暴露。默认值必须是安全的那个，
 * 不共享要用显式配置 {@code agentos.session.store=memory} 才开启（仅测试）。
 */
@Configuration
public class SessionStoreConfiguration {

  /** 配置键：切换会话存储实现。 */
  public static final String STORE_PROPERTY = "agentos.session.store";

  /** 内存实现的值，仅用于测试。 */
  public static final String IN_MEMORY = "memory";

  /**
   * 共享会话存储（默认）。
   *
   * @param dataSource 数据源
   * @return 基于 PostgreSQL 的存储
   */
  @Bean
  @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = "jdbc", matchIfMissing = true)
  public SessionStore jdbcSessionStore(DataSource dataSource) {
    return new JdbcSessionStore(dataSource);
  }

  /**
   * 进程内会话存储，仅供单元测试与本地演示。
   *
   * @return 内存存储
   */
  @Bean
  @ConditionalOnProperty(name = STORE_PROPERTY, havingValue = IN_MEMORY)
  public SessionStore inMemorySessionStore() {
    return new InMemorySessionStore();
  }
}
