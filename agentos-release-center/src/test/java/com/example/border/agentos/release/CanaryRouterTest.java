// d:\myproject\agentos-platform\agentos-release-center\src\test\java\com\example\border\agentos\release\CanaryRouterTest.java
package com.example.border.agentos.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.release.ArtifactKind;
import com.example.border.agentos.spi.release.ArtifactVersionRequest;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 灰度流量路由执行测试。 */
class CanaryRouterTest {

  private static final String ARTIFACT = "customer-order";

  private ReleaseService service;
  private CanaryRouter router;

  @BeforeEach
  void setUp() {
    service = new ReleaseService(new InMemoryReleaseRepository(), "demo-user");
    for (String version : new String[] {"V1", "V2"}) {
      service.registerVersion(
          new ArtifactVersionRequest(ARTIFACT, ArtifactKind.ONTOLOGY, version, "ref/" + version, "d"));
    }
    router = new CanaryRouter(service);
  }

  private void release(String version, int canaryPercent) {
    service.release(new ReleaseRequest(ARTIFACT, version, ReleaseEnvironment.PRODUCTION, canaryPercent));
  }

  @Test
  @DisplayName("同一主体多次查询稳定命中且桶值可解释")
  void sameSubjectStable() {
    release("V1", 100);
    release("V2", 50);
    CanaryRouting first = router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "user-1");
    CanaryRouting second = router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "user-1");
    assertThat(second).isEqualTo(first);
    assertThat(first.bucket()).isBetween(0, 99);
    assertThat(first.canaryVersion()).isEqualTo("V2");
    assertThat(first.stableVersion()).isEqualTo("V1");
    assertThat(first.routedVersion()).isIn("V1", "V2");
    assertThat(first.route()).isEqualTo(first.routedVersion().equals("V2") ? "CANARY" : "STABLE");
  }

  @Test
  @DisplayName("0% 时全部走稳定版；100% 时全部走灰度版")
  void percentBoundaries() {
    release("V1", 100);
    release("V2", 0);
    CanaryRouting zero = router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "any-user");
    assertThat(zero.routedVersion()).isEqualTo("V1");
    assertThat(zero.route()).isEqualTo("STABLE");

    release("V2", 100);
    CanaryRouting hundred = router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "any-user");
    assertThat(hundred.routedVersion()).isEqualTo("V2");
    assertThat(hundred.route()).isEqualTo("CANARY");
  }

  @Test
  @DisplayName("无稳定版时如实标注且全部命中当前版本")
  void noStableVersionIsHonest() {
    release("V2", 10);
    CanaryRouting routing = router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "user-9");
    assertThat(routing.stableVersion()).isNull();
    assertThat(routing.routedVersion()).isEqualTo("V2");
    assertThat(routing.route()).isEqualTo("CANARY");
  }

  @Test
  @DisplayName("空主体被拒绝")
  void blankSubjectRejected() {
    release("V1", 100);
    assertThatThrownBy(() -> router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "  "))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
  }

  @Test
  @DisplayName("从未发布被拒绝且查询不污染发布历史")
  void neverReleasedRejectedAndHistoryUnchanged() {
    assertThatThrownBy(() -> router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "user-1"))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.RELEASE_VERSION_NOT_FOUND);

    release("V1", 100);
    release("V2", 50);
    int before = service.history(ARTIFACT, ReleaseEnvironment.PRODUCTION).size();
    router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "user-2");
    router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "user-3");
    assertThat(service.history(ARTIFACT, ReleaseEnvironment.PRODUCTION)).hasSize(before);
  }

  @Test
  @DisplayName("不同主体存在分流差异（确定性而非全员同桶）")
  void differentSubjectsDivert() {
    release("V1", 100);
    release("V2", 50);
    java.util.Set<String> versions = new java.util.HashSet<>();
    for (int i = 0; i < 40; i++) {
      versions.add(router.route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "user-" + i).routedVersion());
    }
    assertThat(versions).containsExactlyInAnyOrder("V1", "V2");
  }
}
