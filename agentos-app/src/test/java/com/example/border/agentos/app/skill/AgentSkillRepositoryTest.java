// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\skill\AgentSkillRepositoryTest.java
package com.example.border.agentos.app.skill;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.app.config.SkillCapabilityConfiguration;
import io.github.itaudio.agentplatform.adapter.skill.jdbc.JdbcSkillRepository;
import io.github.itaudio.agentplatform.spi.skill.SkillDescriptor;
import io.github.itaudio.agentplatform.spi.skill.SkillRepository;
import io.github.itaudio.agentplatform.spi.skill.SkillRepository.SkillRepositoryException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 技能仓库加载测试（真实 PostgreSQL）。
 *
 * <p>关键性质：读取 AgentOS 自有表；空内容跳过；查询失败必须抛出而不是返回空列表。
 *
 * <p>为什么用真实数据库而不是嵌入式：技能表使用 schema 与 PostgreSQL 特有类型，
 * 嵌入式数据库无法忠实复现这些语义。
 */
class AgentSkillRepositoryTest {

  private static final String HOST = System.getenv().getOrDefault("AGENTOS_DB_HOST", "localhost");
  private static final String PORT = System.getenv().getOrDefault("AGENTOS_DB_PORT", "55432");
  private static final String DATABASE = System.getenv().getOrDefault("AGENTOS_DB_NAME", "agentos");
  private static final String USER = System.getenv().getOrDefault("AGENTOS_DB_USER", "agentos_app");
  private static final String PASSWORD =
      System.getenv().getOrDefault("AGENTOS_DB_PASSWORD", "agentos_app");

  private DataSource dataSource;
  private JdbcTemplate jdbc;
  private SkillRepository repository;
  // 每轮测试使用唯一租户与唯一 skill_id，避免共享数据库残留和并行执行污染。
  private String tenantId;
  private String skillIdA;
  private String skillIdB;
  private String emptySkillId;

  @BeforeEach
  void setUp() {
    PGSimpleDataSource pg = new PGSimpleDataSource();
    pg.setUrl("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE);
    pg.setUser(USER);
    pg.setPassword(PASSWORD);
    dataSource = pg;
    jdbc = new JdbcTemplate(dataSource);
    // 表由属主执行迁移创建；应用角色无建表权限，测试不自建表。
    String suffix = UUID.randomUUID().toString();
    tenantId = "tenant-skill-" + suffix;
    skillIdA = "s1-" + suffix;
    skillIdB = "s2-" + suffix;
    emptySkillId = "empty-" + suffix;
    cleanSkills();
    repository = SkillCapabilityConfiguration.jdbcSkillRepository(dataSource, 50);
  }

  /**
   * 清空指定租户的技能。
   *
   * <p>为什么不用一句裸 DELETE：启用 RLS 后，
   * 未设置 {@code app.tenant_id} 的连接看不到任何行，DELETE 会静默删掉 0 行，
   * 上一轮测试的残留就会在下一轮触发主键冲突。
   * 因此必须在同一连接上先设置租户、再删除。
   */
  private void cleanSkills() {
    try (Connection connection = dataSource.getConnection();
        Statement statement = connection.createStatement()) {
      statement.execute("SET app.tenant_id = '" + tenantId + "'");
      statement.execute("DELETE FROM agentos.agent_skill WHERE tenant_id = '" + tenantId + "'");
    } catch (SQLException exception) {
      throw new IllegalStateException("清理技能表失败", exception);
    }
  }

  @Test
  @DisplayName("加载：返回带内容的技能，来源为 DB")
  void loadsSkills() {
    insert(skillIdA, "审查", "审查变更", "步骤一");
    insert(skillIdB, "归档", "归档变更", "步骤二");

    List<SkillDescriptor> skills = repository.load();

    assertThat(skills).extracting(SkillDescriptor::id)
        .contains(skillIdA, skillIdB);
    assertThat(skills).allSatisfy(skill -> assertThat(skill.source()).isEqualTo("DB"));
  }

  @Test
  @DisplayName("空内容：被跳过而不是生成空技能")
  void skipsBlankContent() {
    insert(emptySkillId, "空技能", "无内容", "   ");

    // 仓库查询不按租户过滤，共享库中可能有其他残留行；关键断言是空内容技能不出现。
    assertThat(repository.load()).extracting(SkillDescriptor::id)
        .doesNotContain(emptySkillId);
  }

  @Test
  @DisplayName("查询失败：抛出仓库异常而不是返回空列表")
  void queryFailurePropagates() {
    // 用一个指向不存在表的查询来制造失败：不删除真实表，
    // 避免测试之间互相影响，也避免依赖建表权限。
    SkillRepository broken = new JdbcSkillRepository(
        dataSource::getConnection,
        "SELECT skill_id, skill_name, skill_description, skill_content"
            + " FROM agentos.not_existing_skill",
        50);

    assertThatThrownBy(broken::load).isInstanceOf(SkillRepositoryException.class);
  }

  private void insert(String id, String name, String description, String content) {
    jdbc.update("INSERT INTO agentos.agent_skill (skill_id, skill_name, skill_description,"
            + " skill_content, tenant_id) VALUES (?,?,?,?,?)",
        id, name, description, content, tenantId);
  }
}
