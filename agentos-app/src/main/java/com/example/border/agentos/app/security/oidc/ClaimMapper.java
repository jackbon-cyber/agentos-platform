// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\security\oidc\ClaimMapper.java
package com.example.border.agentos.app.security.oidc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 把已校验的 OIDC 声明映射为平台身份（用户、Workspace、角色）。
 *
 * <p>为什么只在验签之后调用：声明在验签前完全不可信。
 *
 * <p>为什么不接受客户端传入的 Workspace 或角色：
 * 那等于把授权决定交给调用方。身份只能来自 IdP 签名保护的声明。
 */
public class ClaimMapper {

  private final OidcProperties properties;

  /**
   * 构造映射器。
   *
   * @param properties 配置
   */
  public ClaimMapper(OidcProperties properties) {
    this.properties = properties;
  }

  /**
   * 映射后的身份。
   *
   * @param userId 用户标识
   * @param workspaceId 工作空间
   * @param role 角色
   */
  public record MappedIdentity(String userId, String workspaceId, String role) {}

  /**
   * 执行映射。
   *
   * @param claims 已校验声明
   * @return 身份
   * @throws OidcException 缺少可映射的身份信息
   */
  public MappedIdentity map(Map<String, Object> claims) {
    String userId = OidcTokenVerifier.subject(claims);
    if (userId == null) {
      throw new OidcException(OidcException.Reason.MISSING_CLAIM, "缺少 sub");
    }

    List<String> groups = groupsOf(claims);

    String workspaceId = firstClaim(claims, properties.workspaceClaim());
    if (workspaceId == null) {
      workspaceId = mapGroup(groups, properties.groupToWorkspace());
    }
    String role = firstClaim(claims, properties.roleClaim());
    if (role == null) {
      role = mapGroup(groups, properties.groupToRole());
    }

    if (workspaceId == null) {
      // 没有 Workspace 就无法推导租户。默认放行会让令牌落到某个共享租户上，必须拒绝。
      throw new OidcException(
          OidcException.Reason.MISSING_CLAIM, "缺少 Workspace 声明: " + properties.workspaceClaim());
    }
    return new MappedIdentity(userId, workspaceId, role == null ? "VIEWER" : role);
  }

  private String firstClaim(Map<String, Object> claims, String name) {
    if (name == null || name.isBlank()) {
      return null;
    }
    Object value = claims.get(name);
    if (value instanceof Collection<?> many) {
      for (Object item : many) {
        if (item != null && !item.toString().isBlank()) {
          return item.toString();
        }
      }
      return null;
    }
    return value == null || value.toString().isBlank() ? null : value.toString();
  }

  private String mapGroup(List<String> groups, Map<String, String> mapping) {
    for (String group : groups) {
      String mapped = mapping.get(group);
      if (mapped != null) {
        return mapped;
      }
    }
    return null;
  }

  private List<String> groupsOf(Map<String, Object> claims) {
    List<String> groups = new ArrayList<>();
    for (String name : properties.groupClaimNames()) {
      Object value = claims.get(name);
      if (value instanceof Collection<?> many) {
        for (Object item : many) {
          groups.add(String.valueOf(item));
        }
      } else if (value != null) {
        groups.add(value.toString());
      }
    }
    return groups;
  }
}
