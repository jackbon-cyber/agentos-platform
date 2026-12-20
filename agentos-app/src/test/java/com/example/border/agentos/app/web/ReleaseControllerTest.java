// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\web\ReleaseControllerTest.java
package com.example.border.agentos.app.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.border.agentos.app.release.ReleaseAuditRecorder;
import com.example.border.agentos.release.ReleaseRepository;
import com.example.border.agentos.spi.release.ArtifactKind;
import com.example.border.agentos.spi.release.ArtifactVersion;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import com.example.border.platform.model.TenantContext;
import io.github.itaudio.agentplatform.spi.governance.AuditAction;
import io.github.itaudio.agentplatform.spi.governance.AuditEvent;
import io.github.itaudio.agentplatform.spi.governance.store.AuditEventStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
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
 * 发布端点测试。
 *
 * <p>为什么用内存替身：这里只验证路由、参数绑定与状态码映射，
 * 租户隔离与并发由存储测试覆盖。
 */
@WebMvcTest(ReleaseController.class)
@Import(ReleaseControllerTest.RepositoryConfiguration.class)
class ReleaseControllerTest {

  /** 内存替身：保留追加语义，供断言使用。 */
  static final class InMemoryReleaseRepository implements ReleaseRepository {
    final List<ArtifactVersion> versions = new ArrayList<>();
    final List<ReleaseRecord> releases = new ArrayList<>();

    @Override
    public void saveVersion(ArtifactVersion version) {
      versions.add(version);
    }

    @Override
    public Optional<ArtifactVersion> findVersion(String artifactId, String version) {
      return versions.stream()
          .filter(v -> v.artifactId().equals(artifactId) && v.version().equals(version))
          .findFirst();
    }

    @Override
    public List<ArtifactVersion> listVersions(String artifactId) {
      return versions.stream().filter(v -> v.artifactId().equals(artifactId)).toList();
    }

  @Override
  public <T> T withEnvironmentLock(
      String artifactId,
      ReleaseEnvironment environment,
      Function<List<ReleaseRecord>, T> work) {
    List<ReleaseRecord> history =
        releases.stream()
            .filter(r -> r.artifactId().equals(artifactId) && r.environment() == environment)
            .toList()
            .reversed();
    return work.apply(history);
  }

    @Override
    public void appendRelease(ReleaseRecord record) {
      releases.add(record);
    }
  }

  @TestConfiguration
  static class RepositoryConfiguration {
    @Bean
    ReleaseRepository releaseRepository() {
      return new InMemoryReleaseRepository();
    }

    /** 审计替身：只记录，供断言使用。 */
    @Bean
    AuditEventStore auditEventStore() {
      return new AuditEventStore() {
        final List<AuditEvent> events = new ArrayList<>();

        @Override
        public void append(AuditEvent event) {
          events.add(event);
        }

        @Override
        public List<AuditEvent> search(
            String actor, String target, AuditAction action, Instant from, Instant to) {
          return events.stream().filter(e -> target == null || target.equals(e.target())).toList();
        }

        @Override
        public long count() {
          return events.size();
        }
      };
    }

    @Bean
    ReleaseAuditRecorder releaseAuditRecorder(AuditEventStore auditEventStore) {
      // 与测试类共享同一个上下文实例：审计写入发生在请求线程内，
      // 由测试在调用 mockMvc 时用 callInTenant 包裹。
      return new ReleaseAuditRecorder(auditEventStore, ReleaseControllerTest.TEST_TENANT);
    }
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private ReleaseRepository repository;

  /** 与审计记录器共享的租户上下文。 */
  static final TenantContext TEST_TENANT = new TenantContext();

  /** 真实审计存储（内存）：用于断言发布与回滚被留痕。 */
  @Autowired private AuditEventStore auditEventStore;

  private static final String ARTIFACT = "customer-order";

  @BeforeEach
  void seed() {
    InMemoryReleaseRepository memory = (InMemoryReleaseRepository) repository;
    memory.versions.clear();
    memory.releases.clear();
    repository.saveVersion(
        new ArtifactVersion(ARTIFACT, ArtifactKind.ONTOLOGY, "V1", "ref/V1", "d", Instant.now()));
    repository.saveVersion(
        new ArtifactVersion(ARTIFACT, ArtifactKind.ONTOLOGY, "V2", "ref/V2", "d", Instant.now()));
  }

  @Test
  @DisplayName("发布成功返回 200 与记录")
  void releaseReturnsRecord() throws Exception {
    TEST_TENANT.runInTenant(
        com.example.border.platform.model.TenantId.of("tenant-a"),
        () ->
            {
              try {
                mockMvc
                    .perform(
                        post("/api/agentos/releases")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(
                                "{\"artifactId\":\"customer-order\",\"version\":\"V1\","
                                    + "\"environment\":\"STAGING\",\"canaryPercent\":20}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.version").value("V1"))
                    .andExpect(jsonPath("$.canaryPercent").value(20));
              } catch (Exception exception) {
                throw new IllegalStateException(exception);
              }
            });
  }

  @Test
  @DisplayName("发布不存在的版本返回 404")
  void releaseUnknownVersionReturns404() throws Exception {
    mockMvc
        .perform(
            post("/api/agentos/releases")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"artifactId\":\"customer-order\",\"version\":\"V9\","
                        + "\"environment\":\"STAGING\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RELEASE_VERSION_NOT_FOUND"));
  }

  @Test
  @DisplayName("非法灰度比例返回 400")
  void invalidCanaryReturns400() throws Exception {
    mockMvc
        .perform(
            post("/api/agentos/releases")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"artifactId\":\"customer-order\",\"version\":\"V1\","
                        + "\"environment\":\"STAGING\",\"canaryPercent\":101}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
  }

  @Test
  @DisplayName("从未发布时查询生效版本返回 204")
  void currentWithoutReleaseReturns204() throws Exception {
    mockMvc
        .perform(
            get("/api/agentos/releases/current")
                .param("artifactId", ARTIFACT)
                .param("environment", "PRODUCTION"))
        .andExpect(status().isNoContent());
  }

  @Test
  @DisplayName("无历史可回滚时返回 409")
  void rollbackWithoutHistoryReturns409() throws Exception {
    mockMvc
        .perform(
            post("/api/agentos/releases/rollback")
                .param("artifactId", ARTIFACT)
                .param("environment", "PRODUCTION"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("RELEASE_NOTHING_TO_ROLLBACK"));
  }

  @Test
  @DisplayName("登记重复版本返回 409")
  void duplicateVersionReturns409() throws Exception {
    mockMvc
        .perform(
            post("/api/agentos/releases/versions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"artifactId\":\"customer-order\",\"artifactKind\":\"ONTOLOGY\","
                        + "\"version\":\"V1\",\"contentRef\":\"ref/V1\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("RELEASE_VERSION_CONFLICT"));
  }
}
