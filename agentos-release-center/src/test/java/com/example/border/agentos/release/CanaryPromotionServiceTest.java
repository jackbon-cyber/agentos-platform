// d:\myproject\agentos-platform\agentos-release-center\src\test\java\com\example\border\agentos\release\CanaryPromotionServiceTest.java
package com.example.border.agentos.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.release.ArtifactKind;
import com.example.border.agentos.spi.release.ArtifactVersionRequest;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import com.example.border.agentos.spi.release.ReleaseRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 灰度晋升测试：单调递增守卫与路由生效。 */
class CanaryPromotionServiceTest {

  private static final String ARTIFACT = "customer-order";

  private ReleaseService service;
  private CanaryPromotionService promotion;

  @BeforeEach
  void setUp() {
    service = new ReleaseService(new InMemoryReleaseRepository(), "demo-user");
    service.registerVersion(new ArtifactVersionRequest(
        ARTIFACT, ArtifactKind.ONTOLOGY, "V1", "ref/V1", "d"));
    service.registerVersion(new ArtifactVersionRequest(
        ARTIFACT, ArtifactKind.ONTOLOGY, "V2", "ref/V2", "d"));
    service.release(new ReleaseRequest(ARTIFACT, "V1", ReleaseEnvironment.PRODUCTION, 100));
    service.release(new ReleaseRequest(ARTIFACT, "V2", ReleaseEnvironment.PRODUCTION, 10));
    promotion = new CanaryPromotionService(service);
  }

  @Test
  @DisplayName("晋升追加同版本更高比例记录，路由随之生效")
  void promoteIncreasesPercent() {
    ReleaseRecord promoted = promotion.promote(ARTIFACT, ReleaseEnvironment.PRODUCTION, 50);

    assertThat(promoted.version()).isEqualTo("V2");
    assertThat(promoted.canaryPercent()).isEqualTo(50);
    assertThat(service.history(ARTIFACT, ReleaseEnvironment.PRODUCTION)).hasSize(3);
    CanaryRouting routing = new CanaryRouter(service)
        .route(ARTIFACT, ReleaseEnvironment.PRODUCTION, "tenant-a", "user-1");
    assertThat(routing.canaryPercent()).isEqualTo(50);
  }

  @Test
  @DisplayName("非递增或越界目标被拒绝且历史不变；从未发布被拒绝")
  void invalidTargetsRejected() {
    assertThatThrownBy(() -> promotion.promote(ARTIFACT, ReleaseEnvironment.PRODUCTION, 10))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
    assertThatThrownBy(() -> promotion.promote(ARTIFACT, ReleaseEnvironment.PRODUCTION, 5))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
    assertThatThrownBy(() -> promotion.promote(ARTIFACT, ReleaseEnvironment.PRODUCTION, 101))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.INVALID_REQUEST);
    assertThatThrownBy(() -> promotion.promote("never-" + ARTIFACT, ReleaseEnvironment.PRODUCTION, 50))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.RELEASE_VERSION_NOT_FOUND);
    assertThat(service.history(ARTIFACT, ReleaseEnvironment.PRODUCTION)).hasSize(2);
  }
}
