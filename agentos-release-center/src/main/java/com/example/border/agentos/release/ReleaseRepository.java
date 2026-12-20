// d:\myproject\agentos-platform\agentos-release-center\src\main\java\com\example\border\agentos\release\ReleaseRepository.java
package com.example.border.agentos.release;

import com.example.border.agentos.spi.release.ArtifactVersion;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * 发布数据的存储端口。
 *
 * <p>为什么是接口：单元测试用内存实现，生产用 JDBC 实现，
 * 发布规则不依赖数据库即可验证。
 */
public interface ReleaseRepository {

  /**
   * 保存一个制品版本。
   *
   * @param version 版本快照
   */
  void saveVersion(ArtifactVersion version);

  /**
   * 按制品与版本号查找。
   *
   * @param artifactId 制品标识
   * @param version 版本号
   * @return 版本，不存在时为空
   */
  Optional<ArtifactVersion> findVersion(String artifactId, String version);

  /**
   * 列出某个制品的全部版本（新版本在前）。
   *
   * @param artifactId 制品标识
   * @return 版本列表
   */
  List<ArtifactVersion> listVersions(String artifactId);

  /**
   * 在该 (制品, 环境) 的排他锁内执行一段工作。
   *
   * <p>为什么要把「读历史」与「写记录」放进同一个回调：
   * 锁是事务级的。若读取与写入分属两个事务，锁在读取事务提交时就已释放，
   * 两个并发发布会同时读到同一个当前版本，双双成功。
   *
   * @param artifactId 制品标识
   * @param environment 环境
   * @param work 入参为历史记录（最新在前），返回值原样返回
   * @param <T> 返回类型
   * @return 回调的返回值
   */
  <T> T withEnvironmentLock(
      String artifactId, ReleaseEnvironment environment, Function<List<ReleaseRecord>, T> work);

  /**
   * 追加一条发布记录。
   *
   * <p>只能在 {@link #withEnvironmentLock} 的回调内调用，以保证并发正确性。
   *
   * @param record 发布记录
   */
  void appendRelease(ReleaseRecord record);
}
