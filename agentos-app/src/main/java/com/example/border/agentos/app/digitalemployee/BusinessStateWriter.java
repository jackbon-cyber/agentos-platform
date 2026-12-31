// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\digitalemployee\BusinessStateWriter.java
package com.example.border.agentos.app.digitalemployee;

/**
 * 业务状态回写端口：把外部系统（CRM 同步桩）的真实结果写入 {@code business_state}。
 *
 * <p>为什么区分读端口与写端口：{@link com.example.border.agentos.bridge.ontology.action.BusinessStateReader}
 * 属于桥接层只读契约，避免让守卫依赖写能力；写入由组合根在动作执行后显式完成。
 */
public interface BusinessStateWriter {

  /**
   * 回写业务状态。
   *
   * @param tenantId 租户标识
   * @param stateKey 状态键
   * @param stateValue 状态值
   */
  void write(String tenantId, String stateKey, String stateValue);
}
