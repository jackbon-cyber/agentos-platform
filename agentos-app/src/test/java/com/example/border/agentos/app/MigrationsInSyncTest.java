// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\MigrationsInSyncTest.java
package com.example.border.agentos.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 迁移脚本在源码目录与部署目录之间必须一致。
 *
 * <p>为什么需要这个测试：Kustomize 默认不允许引用目录之外的文件，
 * 所以部署清单需要自带一份 SQL 副本。两份副本一旦漂移，
 * 集群里执行的迁移就不是我们测试过的那一份，而这件事在运行时很难被发现。
 */
class MigrationsInSyncTest {

  private static final Path SOURCE =
      Path.of("src", "main", "resources", "db", "migration");

  private static final Path DEPLOY = Path.of("..", "deploy", "k8s", "base", "migrations");

  @Test
  @DisplayName("部署目录中的迁移脚本与源码逐字节一致，且不多不少")
  void deployMigrationsMatchSource() throws IOException {
    List<String> sourceFiles = sqlFiles(SOURCE);
    assertThat(sourceFiles).as("源码目录必须有迁移脚本").isNotEmpty();
    assertThat(sqlFiles(DEPLOY))
        .as("部署目录的迁移文件集合必须与源码一致")
        .containsExactlyInAnyOrderElementsOf(sourceFiles);

    for (String name : sourceFiles) {
      assertThat(Files.readString(DEPLOY.resolve(name), StandardCharsets.UTF_8))
          .as("迁移脚本 %s 已在部署目录被修改，需要从源码重新复制", name)
          .isEqualTo(Files.readString(SOURCE.resolve(name), StandardCharsets.UTF_8));
    }
  }

  private List<String> sqlFiles(Path directory) throws IOException {
    try (Stream<Path> stream = Files.list(directory)) {
      return stream
          .map(path -> path.getFileName().toString())
          .filter(name -> name.endsWith(".sql"))
          .sorted()
          .toList();
    }
  }
}
