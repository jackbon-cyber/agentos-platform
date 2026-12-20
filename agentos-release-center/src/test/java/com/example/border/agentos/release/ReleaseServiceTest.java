// d:\myproject\agentos-platform\agentos-release-center\src\test\java\com\example\border\agentos\release\ReleaseServiceTest.java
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

/** 发布规则测试。 */
class ReleaseServiceTest {

  private static final String ARTIFACT = "customer-order";
  private InMemoryReleaseRepository repository;
  private ReleaseService service;

  @BeforeEach
  void setUp() {
    repository = new InMemoryReleaseRepository();
    service = new ReleaseService(repository, "demo-user");
    register("V1");
    register("V2");
    register("V3");
  }

  private void register(String version) {
    service.registerVersion(
        new ArtifactVersionRequest(
            ARTIFACT, ArtifactKind.ONTOLOGY, version, "ref/" + version, "desc " + version));
  }

  private ReleaseRecord releaseTo(ReleaseEnvironment env, String version, Integer canary) {
    return service.release(new ReleaseRequest(ARTIFACT, version, env, canary));
  }

  @Test
  @DisplayName("发布后生效版本为该版本")
  void releaseBecomesCurrent() {
    releaseTo(ReleaseEnvironment.STAGING, "V2", null);

    assertThat(service.current(ARTIFACT, ReleaseEnvironment.STAGING))
        .get()
        .extracting(ReleaseRecord::version)
        .isEqualTo("V2");
  }

  @Test
  @DisplayName("再次发布替换生效版本且保留历史")
  void releaseReplacesButKeepsHistory() {
    releaseTo(ReleaseEnvironment.STAGING, "V2", null);
    releaseTo(ReleaseEnvironment.STAGING, "V3", null);

    assertThat(service.current(ARTIFACT, ReleaseEnvironment.STAGING))
        .get()
        .extracting(ReleaseRecord::version)
        .isEqualTo("V3");
    assertThat(service.history(ARTIFACT, ReleaseEnvironment.STAGING)).hasSize(2);
  }

  @Test
  @DisplayName("灰度比例被记录")
  void canaryPercentRecorded() {
    ReleaseRecord record = releaseTo(ReleaseEnvironment.PRODUCTION, "V2", 20);

    assertThat(record.canaryPercent()).isEqualTo(20);
  }

  @Test
  @DisplayName("未指定灰度比例时为全量")
  void canaryDefaultsToFull() {
    ReleaseRecord record = releaseTo(ReleaseEnvironment.PRODUCTION, "V2", null);

    assertThat(record.canaryPercent()).isEqualTo(ReleaseRequest.FULL_CANARY_PERCENT);
  }

  @Test
  @DisplayName("回滚恢复到上一个版本并留下回滚记录")
  void rollbackRestoresPrevious() {
    releaseTo(ReleaseEnvironment.STAGING, "V2", null);
    releaseTo(ReleaseEnvironment.STAGING, "V3", null);

    ReleaseRecord rollback = service.rollback(ARTIFACT, ReleaseEnvironment.STAGING);

    assertThat(rollback.rollback()).isTrue();
    assertThat(rollback.version()).isEqualTo("V2");
    assertThat(service.current(ARTIFACT, ReleaseEnvironment.STAGING))
        .get()
        .extracting(ReleaseRecord::version)
        .isEqualTo("V2");
  }

  @Test
  @DisplayName("没有历史时回滚被拒绝且不写入数据")
  void rollbackWithoutHistoryIsRejected() {
    assertThatThrownBy(() -> service.rollback(ARTIFACT, ReleaseEnvironment.PRODUCTION))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.RELEASE_NOTHING_TO_ROLLBACK);

    assertThat(service.history(ARTIFACT, ReleaseEnvironment.PRODUCTION)).isEmpty();
  }

  @Test
  @DisplayName("只有一次发布时回滚也被拒绝")
  void rollbackWithSingleReleaseIsRejected() {
    releaseTo(ReleaseEnvironment.STAGING, "V1", null);

    assertThatThrownBy(() -> service.rollback(ARTIFACT, ReleaseEnvironment.STAGING))
        .isInstanceOf(BridgeException.class);
  }

  @Test
  @DisplayName("发布不存在的版本被拒绝")
  void releaseUnknownVersionIsRejected() {
    assertThatThrownBy(
            () ->
                service.release(
                    new ReleaseRequest(ARTIFACT, "V9", ReleaseEnvironment.STAGING, null)))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.RELEASE_VERSION_NOT_FOUND);
  }

  @Test
  @DisplayName("重复登记同一版本被拒绝")
  void duplicateVersionIsRejected() {
    assertThatThrownBy(() -> register("V1"))
        .isInstanceOf(BridgeException.class)
        .extracting(ex -> ((BridgeException) ex).errorCode())
        .isEqualTo(AgentOsErrorCode.RELEASE_VERSION_CONFLICT);
  }

  @Test
  @DisplayName("非法灰度比例在构造请求时即被拒绝")
  void invalidCanaryIsRejected() {
    assertThatThrownBy(
            () -> new ReleaseRequest(ARTIFACT, "V1", ReleaseEnvironment.STAGING, 101))
        .isInstanceOf(IllegalArgumentException.class);

    assertThatThrownBy(
            () -> new ReleaseRequest(ARTIFACT, "V1", ReleaseEnvironment.STAGING, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("不同环境互不影响")
  void environmentsAreIndependent() {
    releaseTo(ReleaseEnvironment.STAGING, "V1", null);
    releaseTo(ReleaseEnvironment.PRODUCTION, "V3", null);

    assertThat(service.current(ARTIFACT, ReleaseEnvironment.STAGING))
        .get()
        .extracting(ReleaseRecord::version)
        .isEqualTo("V1");
    assertThat(service.current(ARTIFACT, ReleaseEnvironment.PRODUCTION))
        .get()
        .extracting(ReleaseRecord::version)
        .isEqualTo("V3");
  }
}
