// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\AgentOsApplication.java
package com.example.border.agentos.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * AgentOS 入口。
 *
 * <p>AgentOS 是位于 ontology-platform 与 agent-platform 之上的控制面与编排面，
 * 因此本应用只做装配与协议适配，业务语义委托上游 {@code BusinessService}。
 */
@SpringBootApplication
public class AgentOsApplication {

  /**
   * 启动应用。
   *
   * @param args 命令行参数
   */
  public static void main(String[] args) {
    SpringApplication.run(AgentOsApplication.class, args);
  }
}
