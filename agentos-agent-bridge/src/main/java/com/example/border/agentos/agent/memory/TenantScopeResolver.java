// d:\myproject\agentos-platform\agentos-agent-bridge\src\main\java\com\example\border\agentos\agent\memory\TenantScopeResolver.java
package com.example.border.agentos.agent.memory;

import com.example.border.platform.model.TenantContext;
import io.github.itaudio.agentplatform.spi.memory.MemoryScope;
import io.github.itaudio.agentplatform.spi.memory.ScopeResolver;

/**
 * 基于服务端租户上下文的记忆作用域解析器。
 *
 * <p>为什么租户只来自 {@link TenantContext}：采信请求头或请求体自报的租户
 * 等于放弃隔离，任何调用方都能读写其他租户的记忆。
 *
 * <p>为什么无租户上下文时抛异常而不是退化到默认租户：
 * 退化会把多个租户的记忆静默混在一起，是最难排查的一类数据泄漏。
 *
 * <p>为什么所有者键要去空白：会话来源的空白与大小写不稳定，
 * 不归一化会让同一用户出现多个作用域，表现为「记忆莫名其妙丢了」。
 */
public final class TenantScopeResolver implements ScopeResolver {

  private final TenantContext tenantContext;
  private final String ownerKey;

  /**
   * 构造解析器。
   *
   * @param tenantContext 请求级租户上下文
   * @param ownerKey 所有者键，非空白
   */
  public TenantScopeResolver(TenantContext tenantContext, String ownerKey) {
    if (tenantContext == null) {
      throw new IllegalArgumentException("租户上下文不能为空");
    }
    if (ownerKey == null || ownerKey.isBlank()) {
      throw new IllegalArgumentException("ownerKey 不能为空");
    }
    this.tenantContext = tenantContext;
    this.ownerKey = ownerKey.trim();
  }

  /**
   * 解析当前作用域。
   *
   * @return 记忆作用域
   * @throws IllegalStateException 当前没有租户上下文
   */
  @Override
  public MemoryScope currentScope() {
    return new MemoryScope(tenantContext.requireCurrent().value(), ownerKey);
  }
}
