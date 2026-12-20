// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\audit\AuditDetailRedactorTest.java
package com.example.border.agentos.app.audit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 脱敏测试。
 *
 * <p>核心性质：敏感值绝不落明文；普通文本不被改动。
 */
class AuditDetailRedactorTest {

  @Test
  @DisplayName("含密码的详情：不落明文，出现掩码")
  void redactsPassword() {
    String redacted = AuditDetailRedactor.redact("user=admin password=secret123 target=x");

    assertThat(redacted).doesNotContain("secret123");
    assertThat(redacted).contains("password=");
    assertThat(redacted).contains("user=admin");
  }

  @Test
  @DisplayName("含令牌的详情：不落明文")
  void redactsToken() {
    String redacted = AuditDetailRedactor.redact("token=abc-123-xyz");

    assertThat(redacted).doesNotContain("abc-123-xyz");
  }

  @Test
  @DisplayName("普通详情：不被改动")
  void keepsPlainDetail() {
    String detail = "object=Order:42 level=3";

    assertThat(AuditDetailRedactor.redact(detail)).isEqualTo(detail);
  }

  @Test
  @DisplayName("空详情：原样返回")
  void handlesNull() {
    assertThat(AuditDetailRedactor.redact(null)).isNull();
    assertThat(AuditDetailRedactor.redact("  ")).isEqualTo("  ");
  }
}
