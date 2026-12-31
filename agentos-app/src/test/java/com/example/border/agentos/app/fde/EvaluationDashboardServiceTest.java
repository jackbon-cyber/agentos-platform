// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\fde\EvaluationDashboardServiceTest.java
package com.example.border.agentos.app.fde;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.release.ReleaseRepository;
import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.example.border.agentos.spi.release.ArtifactVersion;
import com.example.border.agentos.spi.release.ReleaseRecord;
import java.util.ArrayList;

/** 统一评估看板聚合测试：有数据与空租户两条路径。 */
class EvaluationDashboardServiceTest {

  /** 内存发布仓库（仅看板读路径需要 current 语义）。 */
  private static final class FakeReleaseRepository implements ReleaseRepository {
    private final List<ReleaseRecord> releases = new ArrayList<>();
    @Override public void saveVersion(ArtifactVersion version) {}
    @Override public Optional<ArtifactVersion> findVersion(String artifactId, String version) {
      return Optional.empty();
    }
    @Override public List<ArtifactVersion> listVersions(String artifactId) { return List.of(); }
    @Override public <T> T withEnvironmentLock(
        String artifactId, ReleaseEnvironment environment, Function<List<ReleaseRecord>, T> work) {
      return work.apply(releases.stream()
          .filter(r -> r.artifactId().equals(artifactId) && r.environment() == environment)
          .toList().reversed());
    }
    @Override public void appendRelease(ReleaseRecord record) { releases.add(record); }
  }

  private EvalLabService evalLabWith(InMemoryEvalRunStore store) {
    return new EvalLabService(Mockito.mock(
        com.example.border.agentos.bridge.ontology.OntologyContextAdapter.class), store);
  }

  @Test
  @DisplayName("聚合评估总数/通过率/遥测分类与当前发布状态，且仅本租户")
  void aggregatesTenantData() {
    InMemoryEvalRunStore store = new InMemoryEvalRunStore();
    store.save("tenant-a", new EvalLabService.EvalRunRecord("r1", "tenant-a", Instant.now(), 4, 3,
        List.of(new EvalLabService.EvalSampleResult("s1", true, "ok", null, null)), store.mode()));
    store.save("tenant-b", new EvalLabService.EvalRunRecord("r2", "tenant-b", Instant.now(), 9, 9,
        List.of(), store.mode()));
    FdeService fde = new FdeService();
    fde.appendTelemetry("tenant-a", new FdeService.TelemetryEvent("RUN_FAILED", "a", "x", null));
    fde.appendTelemetry("tenant-a", new FdeService.TelemetryEvent("RUN_FAILED", "a", "y", null));
    fde.appendTelemetry("tenant-a", new FdeService.TelemetryEvent("RUN_SUCCEEDED", "a", "z", null));
    FakeReleaseRepository releases = new FakeReleaseRepository();
    releases.appendRelease(new ReleaseRecord(
        "art-1", "V2", ReleaseEnvironment.PRODUCTION, 50, "op", false, Instant.now()));

    EvaluationDashboardService dashboard =
        new EvaluationDashboardService(evalLabWith(store), fde, releases);
    EvaluationDashboardService.EvaluationDashboard view =
        dashboard.dashboard("tenant-a", "art-1", ReleaseEnvironment.PRODUCTION);

    assertThat(view.evalRunCount()).isEqualTo(1);
    assertThat(view.totalSamples()).isEqualTo(4);
    assertThat(view.passedSamples()).isEqualTo(3);
    assertThat(view.passRate()).isEqualTo(0.75);
    assertThat(view.telemetryByType()).containsEntry("RUN_FAILED", 2).containsEntry("RUN_SUCCEEDED", 1);
    assertThat(view.currentVersion()).isEqualTo("V2");
    assertThat(view.currentCanaryPercent()).isEqualTo(50);
    assertThat(EvaluationDashboardService.requireEnvironment("art-1", "PRODUCTION"))
        .isEqualTo(ReleaseEnvironment.PRODUCTION);
    assertThatThrownBy(() -> EvaluationDashboardService.requireEnvironment("art-1", "NOPE"))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
  }

  @Test
  @DisplayName("空租户返回零值不报错；内存存储往返与跨租户隔离")
  void emptyTenantAndStoreIsolation() {
    InMemoryEvalRunStore store = new InMemoryEvalRunStore();
    FdeService fde = new FdeService();
    EvaluationDashboardService dashboard = new EvaluationDashboardService(
        evalLabWith(store), fde, new FakeReleaseRepository());

    EvaluationDashboardService.EvaluationDashboard view =
        dashboard.dashboard("tenant-empty", null, null);
    assertThat(view.evalRunCount()).isZero();
    assertThat(view.passRate()).isZero();
    assertThat(view.currentVersion()).isNull();

    EvalLabService.EvalRunRecord record = new EvalLabService.EvalRunRecord(
        "run-x", "tenant-a", Instant.now(), 1, 1,
        List.of(new EvalLabService.EvalSampleResult("s1", true, "ok", null, null)), store.mode());
    store.save("tenant-a", record);
    assertThat(store.get("tenant-a", "run-x")).contains(record);
    assertThat(store.get("tenant-b", "run-x")).isEmpty();
    assertThat(store.list("tenant-b")).isEmpty();
    assertThat(store.mode()).isEqualTo("in-memory");
    assertThat(Map.of()).isEmpty();
  }
}
