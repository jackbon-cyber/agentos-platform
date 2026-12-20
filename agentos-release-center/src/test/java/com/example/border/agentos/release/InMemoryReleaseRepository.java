// d:\myproject\agentos-platform\agentos-release-center\src\test\java\com\example\border\agentos\release\InMemoryReleaseRepository.java
package com.example.border.agentos.release;

import com.example.border.agentos.spi.release.ArtifactVersion;
import com.example.border.agentos.spi.release.ReleaseEnvironment;
import com.example.border.agentos.spi.release.ReleaseRecord;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** 测试用内存仓库：只实现发布规则所需的语义。 */
final class InMemoryReleaseRepository implements ReleaseRepository {

  private final Map<String, ArtifactVersion> versions = new LinkedHashMap<>();
  private final List<ReleaseRecord> releases = new ArrayList<>();

  private static String key(String artifactId, String version) {
    return artifactId + "@" + version;
  }

  @Override
  public void saveVersion(ArtifactVersion version) {
    versions.put(key(version.artifactId(), version.version()), version);
  }

  @Override
  public Optional<ArtifactVersion> findVersion(String artifactId, String version) {
    return Optional.ofNullable(versions.get(key(artifactId, version)));
  }

  @Override
  public List<ArtifactVersion> listVersions(String artifactId) {
    return versions.values().stream()
        .filter(version -> version.artifactId().equals(artifactId))
        .toList()
        .reversed();
  }

  @Override
  public <T> T withEnvironmentLock(
      String artifactId, ReleaseEnvironment environment, Function<List<ReleaseRecord>, T> work) {
    List<ReleaseRecord> history =
        releases.stream()
            .filter(record -> record.artifactId().equals(artifactId))
            .filter(record -> record.environment() == environment)
            .toList()
            .reversed();
    return work.apply(history);
  }

  @Override
  public void appendRelease(ReleaseRecord record) {
    releases.add(record);
  }
}
