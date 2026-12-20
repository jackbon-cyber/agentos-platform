// d:\myproject\agentos-platform\agentos-release-center\src\main\java\com\example\border\agentos\release\ReleaseService.java
package com.example.border.agentos.release;

import com.example.border.agentos.spi.error.AgentOsErrorCode;
import com.example.border.agentos.spi.error.BridgeException;
import com.example.border.agentos.spi.release.ArtifactVersion;
import com.example.border.agentos.spi.release.ArtifactVersionRequest;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import com.example.border.agentos.spi.release.ReleaseRequest;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 发布规则。
 *
 * <p>为什么规则放在这里而不是 Controller：发布、回滚、并发冲突都是业务约束，
 * 只有集中在一处才能被单元测试直接覆盖，也才能保证 REST 与将来其他入口行为一致。
 */
public class ReleaseService {

  /** 需要回滚时，历史中至少要有「当前」和「目标」两条。 */
  private static final int MIN_HISTORY_FOR_ROLLBACK = 2;

  private final ReleaseRepository repository;
  private final String operator;
  private final Consumer<ReleaseRecord> audit;

  /**
   * 构造服务（不记录审计）。
   *
   * @param repository 存储端口
   * @param operator 当前操作者
   */
  public ReleaseService(ReleaseRepository repository, String operator) {
    this(repository, operator, record -> {});
  }

  /**
   * 构造服务。
   *
   * @param repository 存储端口
   * @param operator 当前操作者
   * @param audit 发布与回滚的审计记录器
   */
  public ReleaseService(
      ReleaseRepository repository, String operator, Consumer<ReleaseRecord> audit) {
    if (repository == null) {
      throw new IllegalArgumentException("仓库不能为空");
    }
    if (operator == null || operator.isBlank()) {
      throw new IllegalArgumentException("操作者不能为空");
    }
    this.repository = repository;
    this.operator = operator;
    this.audit = audit == null ? record -> {} : audit;
  }

  /**
   * 登记一个制品版本。
   *
   * @param request 版本请求
   * @return 已保存的版本
   */
  public ArtifactVersion registerVersion(ArtifactVersionRequest request) {
    if (request == null) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "版本请求不能为空");
    }
    ArtifactVersion version = request.toVersion();
    if (repository.findVersion(version.artifactId(), version.version()).isPresent()) {
      throw new BridgeException(
          AgentOsErrorCode.RELEASE_VERSION_CONFLICT,
          "版本已存在: " + version.artifactId() + "@" + version.version());
    }
    repository.saveVersion(version);
    return version;
  }

  /**
   * 列出制品版本。
   *
   * @param artifactId 制品标识
   * @return 版本列表
   */
  public List<ArtifactVersion> listVersions(String artifactId) {
    return repository.listVersions(artifactId);
  }

  /**
   * 发布一个版本到环境。
   *
   * @param request 发布请求
   * @return 发布记录
   */
  public ReleaseRecord release(ReleaseRequest request) {
    if (request == null) {
      throw new BridgeException(AgentOsErrorCode.INVALID_REQUEST, "发布请求不能为空");
    }
    // 版本存在性检查放在锁外：它不依赖历史，放入临界区只会拉长持锁时间。
    if (repository.findVersion(request.artifactId(), request.version()).isEmpty()) {
      throw new BridgeException(
          AgentOsErrorCode.RELEASE_VERSION_NOT_FOUND,
          "版本不存在: " + request.artifactId() + "@" + request.version());
    }
    ReleaseRecord record =
        new ReleaseRecord(
            request.artifactId(),
            request.version(),
            request.environment(),
            request.canaryPercent(),
            operator,
            false,
            null);
    return repository.withEnvironmentLock(
        request.artifactId(),
        request.environment(),
        history -> {
          repository.appendRelease(record);
          audit.accept(record);
          return record;
        });
  }

  /**
   * 回滚到该环境上一个生效版本。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @return 回滚记录
   */
  public ReleaseRecord rollback(String artifactId, ReleaseEnvironment environment) {
    return repository.withEnvironmentLock(
        artifactId,
        environment,
        history -> {
          if (history.size() < MIN_HISTORY_FOR_ROLLBACK) {
            throw new BridgeException(
                AgentOsErrorCode.RELEASE_NOTHING_TO_ROLLBACK,
                "没有可回滚的历史版本: " + artifactId + " @ " + environment);
          }
          // 历史按最新在前：第 0 条是当前生效版本，第 1 条是要回滚到的目标。
          ReleaseRecord target = history.get(1);
          ReleaseRecord record =
              new ReleaseRecord(
                  artifactId,
                  target.version(),
                  environment,
                  target.canaryPercent(),
                  operator,
                  true,
                  null);
          repository.appendRelease(record);
          audit.accept(record);
          return record;
        });
  }

  /**
   * 查询某环境的生效版本。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @return 生效记录，从未发布时为空
   */
  public Optional<ReleaseRecord> current(String artifactId, ReleaseEnvironment environment) {
    List<ReleaseRecord> history =
        repository.withEnvironmentLock(artifactId, environment, list -> list);
    return history.isEmpty() ? Optional.empty() : Optional.of(history.get(0));
  }

  /**
   * 查询发布历史。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @return 全部记录，最新在前
   */
  public List<ReleaseRecord> history(String artifactId, ReleaseEnvironment environment) {
    return repository.withEnvironmentLock(artifactId, environment, list -> list);
  }
}
