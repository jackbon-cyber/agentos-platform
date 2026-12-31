// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\RolePackCatalog.java
package com.example.border.agentos.app.digitalemployee;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 岗位包目录：预置岗位包 + 按编码查询。
 *
 * <p>为什么先做内存目录：岗位包是配置数据，NY阶段需可替换为 DB/JDBC 目录；
 * 目录接口（本类）不变，存储实现后换即可，不影响运行时门禁。
 */
public final class RolePackCatalog {

  /** 客户 VIP 运营岗编码（C001 默认岗位）。 */
  public static final String CUSTOMER_VIP_OPERATOR = "customer-vip-operator";

  private final Map<String, DigitalEmployeeRolePack> packs = new LinkedHashMap<>(16);

  /** 默认目录：装入预置岗位包。 */
  public RolePackCatalog() {
    presets().forEach(pack -> packs.put(pack.roleCode(), pack));
  }

  /**
   * 预置岗位包。
   *
   * @return 不可变预置列表
   */
  public static List<DigitalEmployeeRolePack> presets() {
    DigitalEmployeeRolePack vipOperator = new DigitalEmployeeRolePack(
        CUSTOMER_VIP_OPERATOR,
        "客户 VIP 运营岗",
        List.of("按规则升级达标客户等级", "同步等级到 CRM 并归档审计"),
        List.of("vip-upgrade"),
        List.of("vip-eligibility-assessment", "change-level-execution"),
        List.of("wiki-bridge", "ontology-action"),
        List.of("ChangeLevel"),
        List.of("checkApproval", "ChangeLevel", "crmSync", "readback"),
        AutonomyLevel.L2_SEMI_AUTONOMOUS,
        List.of(new KpiTarget("vip-upgrade-success-rate", "percent", new BigDecimal("99.0")),
            new KpiTarget("postcondition-verified-rate", "percent", new BigDecimal("100"))));
    DigitalEmployeeRolePack processAssistant = new DigitalEmployeeRolePack(
        "process-assistant",
        "流程助理岗",
        List.of("整理流程文档并做 Lint 检查"),
        List.of("process-docs"),
        List.of("wiki-lint"),
        List.of("wiki-bridge"),
        List.of("WikiLint"),
        List.of("loadContext", "lint", "report"),
        AutonomyLevel.L1_ASSISTED,
        List.of(new KpiTarget("lint-pass-rate", "percent", new BigDecimal("95.0"))));
    return List.of(vipOperator, processAssistant);
  }

  /**
   * 按编码查询。
   *
   * @param roleCode 岗位编码
   * @return 岗位包（不存在为空）
   */
  public Optional<DigitalEmployeeRolePack> find(String roleCode) {
    if (roleCode == null || roleCode.isBlank()) {
      return Optional.empty();
    }
    return Optional.ofNullable(packs.get(roleCode.trim()));
  }

  /** 全部岗位包。 @return 不可变列表 */
  public List<DigitalEmployeeRolePack> list() {
    return List.copyOf(packs.values());
  }

  /**
   * 注册/覆盖岗位包。
   *
   * @param pack 岗位包
   */
  public void register(DigitalEmployeeRolePack pack) {
    if (pack == null) {
      throw new IllegalArgumentException("岗位包不能为空");
    }
    packs.put(pack.roleCode(), pack);
  }
}
