// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\SkillCapabilityConfiguration.java
package com.example.border.agentos.app.config;

import com.example.border.agentos.app.skill.ContentRequiredSkillRepository;
import io.github.itaudio.agentplatform.adapter.skill.jdbc.JdbcSkillRepository;
import io.github.itaudio.agentplatform.core.capability.skill.BuiltinSkillScanner;
import io.github.itaudio.agentplatform.core.capability.skill.SkillCapability;
import io.github.itaudio.agentplatform.core.capability.skill.SkillRepositoryRegistry;
import io.github.itaudio.agentplatform.core.capability.skill.SkillScannerRegistry;
import io.github.itaudio.agentplatform.spi.capability.AgentCapability;
import io.github.itaudio.agentplatform.spi.skill.SkillRepository;
import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 技能能力装配。
 *
 * <p>为什么复用上游：上游已提供仓库适配器、扫描器、策展服务与用量追踪，
 * 重造会分裂技能语义并必须自行维护审批与闲置识别。
 *
 * <p>为什么默认关闭：与记忆一致，能力默认不启用，
 * 由部署方显式开启并准备数据库。
 *
 * <p>为什么用条件化 Bean：关闭必须「真的不存在」，
 * 否则会被其他组件误注入。
 */
@Configuration
@ConditionalOnProperty(name = "agentos.skill.enabled", havingValue = "true")
public class SkillCapabilityConfiguration {

  /** 读取 AgentOS 自有技能表的查询。 */
  static final String AGENT_SKILL_QUERY =
      "SELECT skill_id, skill_name, skill_description, skill_content FROM agentos.agent_skill";

  /**
   * 基于 AgentOS 技能表的 JDBC 仓库。
   *
   * <p>为什么必须自定义查询：上游默认查询读 `agent_skill`，
   * 在 AgentOS 中该表不存在，沿用会得到「表不存在」而非「技能为空」。
   *
   * @param dataSource 应用数据源
   * @param maxSkills 单次加载上限
   * @return 仓库
   */
  public static SkillRepository jdbcSkillRepository(DataSource dataSource, int maxSkills) {
    return new ContentRequiredSkillRepository(
        new JdbcSkillRepository(dataSource::getConnection, AGENT_SKILL_QUERY, maxSkills));
  }

  /**
   * 技能仓库注册表。
   *
   * @param dataSource 应用数据源
   * @param maxSkills 最大技能数
   * @return 注册表
   */
  @Bean
  public SkillRepositoryRegistry skillRepositoryRegistry(
      DataSource dataSource,
      @Value("${agentos.skill.max-skills:50}") int maxSkills) {
    requirePositive(maxSkills, "agentos.skill.max-skills");
    return new SkillRepositoryRegistry()
        .register(jdbcSkillRepository(dataSource, maxSkills));
  }

  /**
   * 技能扫描器注册表。
   *
   * <p>为什么注册部署默认扫描器：技能内容直接进入模型上下文，
   * 没有扫描器时候选无人审查。
   *
   * @return 注册表
   */
  @Bean
  public SkillScannerRegistry skillScannerRegistry() {
    return new SkillScannerRegistry()
        .registerDeploymentDefault(new BuiltinSkillScanner());
  }

  /**
   * 技能能力。
   *
   * @param repositoryRegistry 仓库注册表
   * @param scannerRegistry 扫描器注册表
   * @return 能力
   */
  @Bean
  public AgentCapability skillCapability(
      SkillRepositoryRegistry repositoryRegistry,
      SkillScannerRegistry scannerRegistry) {
    return new SkillCapability(
        repositoryRegistry,
        new BuiltinSkillScanner(),
        scannerRegistry,
        Clock.systemUTC());
  }

  private static void requirePositive(int value, String name) {
    if (value <= 0) {
      throw new IllegalArgumentException(name + " 必须大于 0，当前: " + value);
    }
  }
}
