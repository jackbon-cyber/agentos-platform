// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\KpiTarget.java
package com.example.border.agentos.app.digitalemployee;

import java.math.BigDecimal;

/**
 * 岗位包 KPI 目标。
 *
 * @param name 指标名
 * @param unit 单位
 * @param targetValue 目标值（金额/比率敏感数值用 {@link BigDecimal}）
 */
public record KpiTarget(String name, String unit, BigDecimal targetValue) {

  /** 构造校验。 */
  public KpiTarget {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("KPI 指标名不能为空");
    }
    if (unit == null || unit.isBlank()) {
      throw new IllegalArgumentException("KPI 单位不能为空");
    }
    if (targetValue == null) {
      throw new IllegalArgumentException("KPI 目标值不能为空");
    }
  }
}
