// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\persistence\JdbcReleaseRepositoryTest.java
package com.example.border.agentos.app.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.spi.release.ArtifactKind;
import com.example.border.agentos.spi.release.ArtifactVersion;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.dao.DuplicateKeyException;

/**
 * 发布存储测试（真实 PostgreSQL）。
 *
 * <p>为什么需要真实数据库：行级安全与咨询锁都是数据库行为，
 * 用内存替身测试等于没测隔离与并发。
 */
class JdbcReleaseRepositoryTest {

  private static final String HOST = System.getenv().getOrDefault("AGENTOS_DB_HOST", "localhost");
  private static final String PORT = System.getenv().getOrDefault("AGENTOS_DB_PORT", "55432");
  private static final String DATABASE = System.getenv().getOrDefault("AGENTOS_DB_NAME", "agentos");
  private static final String USER = System.getenv().getOrDefault("AGENTOS_DB_USER", "agentos_app");
  private static final String PASSWORD =
      System.getenv().getOrDefault("AGENTOS_DB_PASSWORD", "agentos_app");

  private static final String TENANT_A = "tenant-a";
  private static final String TENANT_B = "tenant-b";

  private TenantContext tenantContext;
  private JdbcReleaseRepository repository;
  private String artifactId;

  @BeforeEach
  void setUp() {
    PGSimpleDataSource pg = new PGSimpleDataSource();
    pg.setUrl("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE);
    pg.setUser(USER);
    pg.setPassword(PASSWORD);
    DataSource dataSource = pg;
    tenantContext = new TenantContext();
    repository = new JdbcReleaseRepository(dataSource, tenantContext);
    // 用唯一制品隔离并行测试的数据。
    artifactId = "artifact-" + UUID.randomUUID();
  }

  private <T> T inTenant(String tenantId, java.util.function.Supplier<T> work) {
    return tenantContext.callInTenant(TenantId.of(tenantId), work::get);
  }

  private ArtifactVersion version(String id, String tag) {
    return new ArtifactVersion(id, ArtifactKind.ONTOLOGY, tag, "ref/" + tag, "desc", null);
  }

  private ReleaseRecord record(String id, String tag, ReleaseEnvironment env) {
    return new ReleaseRecord(id, tag, env, 100, "user-1", false, null);
  }

  @Test
  @DisplayName("保存后可查询，列表新版本在前")
  void saveAndList() {
    inTenant(TENANT_A, () -> {
      repository.saveVersion(version(artifactId, "V1"));
      repository.saveVersion(version(artifactId, "V2"));
      return null;
    });

    List<ArtifactVersion> versions = inTenant(TENANT_A, () -> repository.listVersions(artifactId));

    assertThat(versions).extracting(ArtifactVersion::version).containsExactly("V2", "V1");
    assertThat(inTenant(TENANT_A, () -> repository.findVersion(artifactId, "V1")))
        .isPresent();
  }

  @Test
  @DisplayName("重复版本触发唯一约束")
  void duplicateVersionRejected() {
    inTenant(TENANT_A, () -> {
      repository.saveVersion(version(artifactId, "V1"));
      return null;
    });

    assertThatThrownBy(
            () -> inTenant(TENANT_A, () -> {
              repository.saveVersion(version(artifactId, "V1"));
              return null;
            }))
        .isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  @DisplayName("跨租户不可见")
  void crossTenantInvisible() {
    inTenant(TENANT_A, () -> {
      repository.saveVersion(version(artifactId, "V1"));
      repository.appendRelease(record(artifactId, "V1", ReleaseEnvironment.STAGING));
      return null;
    });

    assertThat(inTenant(TENANT_B, () -> repository.listVersions(artifactId))).isEmpty();
    List<ReleaseRecord> tenantBHistory =
        inTenant(
            TENANT_B,
            () ->
                repository.withEnvironmentLock(
                    artifactId, ReleaseEnvironment.STAGING, (List<ReleaseRecord> list) -> list));
    assertThat(tenantBHistory).isEmpty();
  }

  @Test
  @DisplayName("无租户上下文时拒绝操作而不是返回全部数据")
  void withoutTenantFails() {
    assertThatThrownBy(() -> repository.listVersions(artifactId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("租户上下文");
  }

  @Test
  @DisplayName("发布记录按环境隔离且最新在前")
  void releasesOrderedPerEnvironment() {
    inTenant(TENANT_A, () -> {
      repository.appendRelease(record(artifactId, "V1", ReleaseEnvironment.STAGING));
      repository.appendRelease(record(artifactId, "V2", ReleaseEnvironment.STAGING));
      repository.appendRelease(record(artifactId, "V3", ReleaseEnvironment.PRODUCTION));
      return null;
    });

    List<ReleaseRecord> staging =
        inTenant(
            TENANT_A,
            () ->
                repository.withEnvironmentLock(
                    artifactId, ReleaseEnvironment.STAGING, (List<ReleaseRecord> list) -> list));

    assertThat(staging).extracting(ReleaseRecord::version).containsExactly("V2", "V1");
  }

  @Test
  @DisplayName("并发发布同一环境：锁内串行，历史不丢失")
  void concurrentReleasesAreSerialized() throws Exception {
    int threads = 4;
    java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
    try {
      java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
      List<java.util.concurrent.Future<Integer>> futures = new java.util.ArrayList<>();
      for (int i = 0; i < threads; i++) {
        String tag = "V" + (i + 1);
        futures.add(
            pool.submit(
                () -> {
                  start.await();
                  return inTenant(
                      TENANT_A,
                      () ->
                          repository.withEnvironmentLock(
                              artifactId,
                              ReleaseEnvironment.PRODUCTION,
                              history -> {
                                repository.appendRelease(
                                    record(artifactId, tag, ReleaseEnvironment.PRODUCTION));
                                return history.size();
                              }));
                }));
      }
      start.countDown();
      List<Integer> observedSizes = new java.util.ArrayList<>();
      for (java.util.concurrent.Future<Integer> future : futures) {
        observedSizes.add(future.get(60, java.util.concurrent.TimeUnit.SECONDS));
      }

      // 锁内读到的历史长度必须两两不同：若锁失效，多个线程会读到同样的长度。
      assertThat(observedSizes).doesNotHaveDuplicates();
      List<ReleaseRecord> finalHistory =
          inTenant(
              TENANT_A,
              () ->
                  repository.withEnvironmentLock(
                      artifactId,
                      ReleaseEnvironment.PRODUCTION,
                      (List<ReleaseRecord> list) -> list));
      assertThat(finalHistory).hasSize(threads);
    } finally {
      pool.shutdownNow();
    }
  }
}
