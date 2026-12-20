// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\config\WebCorsConfiguration.java
package com.example.border.agentos.app.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 跨域配置。
 *
 * <p>为什么需要：控制台与后端在开发期是不同端口（不同源），
 * 浏览器会在预检阶段直接拦截请求，表现为「页面无数据但后端日志正常」。
 *
 * <p>为什么不用通配符：允许任意源会让任意网站借用户浏览器调用 AgentOS 的
 * Action 端点，等于放弃同源保护。允许的源由配置显式给出。
 */
@Configuration
public class WebCorsConfiguration implements WebMvcConfigurer {

  private final String[] allowedOrigins;

  /**
   * 构造配置。
   *
   * @param allowedOrigins 允许的来源（逗号分隔）
   */
  public WebCorsConfiguration(
      @Value("${agentos.cors.allowed-origins:http://localhost:5174}")
          String allowedOrigins) {
    this.allowedOrigins = allowedOrigins.split("\\s*,\\s*");
  }

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/api/agentos/**")
        .allowedOrigins(allowedOrigins)
        // PUT/DELETE 是回查规则等资源的写操作所需；
        // 漏掉它们时浏览器预检失败，表现为「页面点了没反应」而没有任何后端日志。
        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
        .allowedHeaders("*")
        .maxAge(3600);
  }
}
