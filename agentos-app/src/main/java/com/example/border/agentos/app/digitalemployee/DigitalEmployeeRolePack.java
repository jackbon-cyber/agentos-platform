// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\DigitalEmployeeRolePack.java
package com.example.border.agentos.app.digitalemployee;

import java.util.List;

/**
 * 数字员工岗位包：一岗的职责/知识/技能/工具/权限/流程 + 一岗五制 + L1–L3 + KPI。
 *
 * <p>为什么岗位包是数据而非代码分支：AI 客服/运营/流程岗应按同一底座以配置复用，
 * 新增岗位 = 新增一条包记录，不在运行时堆 {@code if (role == X)}。
 *
 * <p>一岗五制口径（本阶段文档化假设）：职责清单、知识清单、技能清单、权限清单、考核清单（KPI）。
 *
 * @param roleCode 岗位编码（稳定不变）
 * @param roleName 岗位名称
 * @param responsibilities 职责清单
 * @param knowledgeTopics 知识清单（主题标识）
 * @param skills 技能清单
 * @param tools 工具清单
 * @param permittedActions 权限清单（允许动作）
 * @param workflowSteps 流程步骤
 * @param autonomyLevel 自主等级
 * @param kpiTargets 考核清单（至少一项）
 */
public record DigitalEmployeeRolePack(
    String roleCode,
    String roleName,
    List<String> responsibilities,
    List<String> knowledgeTopics,
    List<String> skills,
    List<String> tools,
    List<String> permittedActions,
    List<String> workflowSteps,
    AutonomyLevel autonomyLevel,
    List<KpiTarget> kpiTargets) {

  /** 构造校验：岗位编码/自主等级不可缺，KPI 至少一项。 */
  public DigitalEmployeeRolePack {
    if (roleCode == null || roleCode.isBlank()) {
      throw new IllegalArgumentException("岗位编码不能为空");
    }
    roleCode = roleCode.trim();
    if (roleName == null || roleName.isBlank()) {
      throw new IllegalArgumentException("岗位名称不能为空");
    }
    responsibilities = freeze(responsibilities, "职责清单");
    knowledgeTopics = freeze(knowledgeTopics, "知识清单");
    skills = freeze(skills, "技能清单");
    tools = freeze(tools, "工具清单");
    permittedActions = freeze(permittedActions, "权限清单");
    workflowSteps = freeze(workflowSteps, "流程步骤");
    if (autonomyLevel == null) {
      throw new IllegalArgumentException("自主等级不能为空");
    }
    if (kpiTargets == null || kpiTargets.isEmpty()) {
      throw new IllegalArgumentException("考核清单(KPI)至少要有一项");
    }
    kpiTargets = List.copyOf(kpiTargets);
  }

  private static List<String> freeze(List<String> values, String label) {
    if (values == null) {
      throw new IllegalArgumentException(label + "不能为空");
    }
    return List.copyOf(values);
  }

  /**
   * 是否授权执行动作。
   *
   * @param actionId 动作标识
   * @return 在权限清单内返回 {@code true}
   */
  public boolean authorizes(String actionId) {
    return actionId != null && permittedActions.contains(actionId.trim());
  }

  /**
   * 本岗位是否要求审批。
   *
   * @param eligibilityRequiresApproval 资格判定是否要求审批
   * @return L1 恒为真；L2 跟随资格判定；L3 恒为假
   */
  public boolean requiresApproval(boolean eligibilityRequiresApproval) {
    return autonomyLevel.requiresApproval(eligibilityRequiresApproval);
  }
}
