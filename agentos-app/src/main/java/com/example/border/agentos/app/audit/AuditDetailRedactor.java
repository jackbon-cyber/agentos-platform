// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\audit\AuditDetailRedactor.java
package com.example.border.agentos.app.audit;

import io.github.itaudio.agentplatform.spi.observability.RedactionPolicy;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 审计详情脱敏。
 *
 * <p>为什么在写入时脱敏而不是读取时：明文一旦落盘，
 * 备份、导出、日志复制都是泄漏面，只在读取路径脱敏无法覆盖它们。
 *
 * <p>为什么不用 {@link RedactionPolicy#forText}：它为日志场景设计，
 * 会对文本做截断并附加摘要（{@code compress}），审计详情需要无损保留，
 * 否则事后追责时关键信息已被截掉。这里只用其共享的敏感键判定
 * （{@link RedactionPolicy#isSensitiveKey}）与掩码常量。
 */
public final class AuditDetailRedactor {

  /** 形如 {@code key=value} 或 {@code key: value} 的片段；值到空白或分隔符为止。 */
  private static final Pattern KEY_VALUE =
      Pattern.compile("([A-Za-z0-9_.-]+)(\\s*[=:]\\s*)([^\\s,;&]+)");

  private AuditDetailRedactor() {
  }

  /**
   * 脱敏一段详情文本：仅遮蔽敏感键的值，其余内容原样保留。
   *
   * @param detail 原始详情，可为空
   * @return 脱敏后的详情；空值原样返回
   */
  public static String redact(String detail) {
    if (detail == null || detail.isBlank()) {
      return detail;
    }
    Matcher matcher = KEY_VALUE.matcher(detail);
    StringBuilder result = new StringBuilder(detail.length());
    while (matcher.find()) {
      String key = matcher.group(1);
      String replacement = RedactionPolicy.isSensitiveKey(key)
          ? key + matcher.group(2) + RedactionPolicy.MASK
          : matcher.group();
      matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
    }
    matcher.appendTail(result);
    return result.toString();
  }
}
