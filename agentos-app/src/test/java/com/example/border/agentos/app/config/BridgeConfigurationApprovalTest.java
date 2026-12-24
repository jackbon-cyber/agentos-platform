// d:\myproject\agentos-platform\agentos-app\src\test\java\com\example\border\agentos\app\config\BridgeConfigurationApprovalTest.java
package com.example.border.agentos.app.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.action.ApprovalWorkflow;
import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 审批工作流装配测试：无配置用内存实现，有配置走远程账本。 */
class BridgeConfigurationApprovalTest {

  private final BridgeConfiguration configuration = new BridgeConfiguration();

  @Test
  @DisplayName("未配置远端地址：保持原有内存审批，向后兼容")
  void blankBaseUriUsesInMemoryApproval() {
    ApprovalWorkflow approvals = configuration.approvalWorkflow("", "", "default", "gate");
    assertThat(approvals).isExactlyInstanceOf(ApprovalWorkflow.class);
    assertThat(configuration.actionEngine(approvals)).isNotNull();
  }

  @Test
  @DisplayName("配置远端地址与令牌：装配远程审批，核心引擎不变")
  void configuredRemoteUsesRemoteApproval() {
    ApprovalWorkflow approvals = configuration.approvalWorkflow(
        "https://data-agent.internal", "token", "agentos", "gate");
    assertThat(approvals).isExactlyInstanceOf(RemoteApprovalWorkflow.class);
    assertThat(configuration.actionEngine(approvals)).isNotNull();
    assertThat(URI.create("https://data-agent.internal").getHost())
        .isEqualTo("data-agent.internal");
  }
}
