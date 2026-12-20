// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\release\ReleaseEnvironment.java
package com.example.border.agentos.spi.release;

/**
 * 发布目标环境。
 *
 * <p>为什么是固定三种：环境决定权限与风险等级，
 * 允许任意环境名会让「生产」被写成别的名字而绕过审批。
 */
public enum ReleaseEnvironment {

  /** 开发环境。 */
  DEV,

  /** 预发环境。 */
  STAGING,

  /** 生产环境。 */
  PRODUCTION
}
