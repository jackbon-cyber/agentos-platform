// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\config\SkillCapabilityConfigurationTest.java
package com.example.border.agentos.app.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.itaudio.agentplatform.core.capability.skill.SkillCapability;
import io.github.itaudio.agentplatform.core.capability.skill.SkillRepositoryRegistry;
import io.github.itaudio.agentplatform.core.capability.skill.SkillScannerRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * 技能装配测试。
 *
 * <p>为什么分两组：默认关闭与显式启用是两条装配路径，
 * 只测一条会漏掉「关闭时其实还有 Bean」。
 */
class SkillCapabilityConfigurationTest {

  @Nested
  @SpringBootTest(properties = "agentos.skill.enabled=false")
  class WhenDisabled {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("默认关闭：无技能能力 Bean")
    void noSkillCapability() {
      assertThat(context.getBeanNamesForType(SkillCapability.class)).isEmpty();
    }
  }

  @Nested
  @SpringBootTest(properties = "agentos.skill.enabled=true")
  class WhenEnabled {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("启用：能力与两个注册表齐全")
    void skillBeansPresent() {
      assertThat(context.getBeanNamesForType(SkillCapability.class)).hasSize(1);
      assertThat(context.getBeanNamesForType(SkillRepositoryRegistry.class)).hasSize(1);
      assertThat(context.getBeanNamesForType(SkillScannerRegistry.class)).hasSize(1);
    }

    @Test
    @DisplayName("启用：仓库注册了 DB 来源，扫描器注册了部署默认")
    void registriesWired() {
      SkillRepositoryRegistry repositories = context.getBean(SkillRepositoryRegistry.class);
      SkillScannerRegistry scanners = context.getBean(SkillScannerRegistry.class);

      assertThat(repositories.registeredSourceIds()).contains("DB");
      assertThat(scanners.deploymentDefault()).isPresent();
    }
  }
}
