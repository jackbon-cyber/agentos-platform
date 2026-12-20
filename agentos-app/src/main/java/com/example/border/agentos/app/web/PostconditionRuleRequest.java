// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\PostconditionRuleRequest.java
package com.example.border.agentos.app.web;

/**
 * 回查规则的请求体。
 *
 * <p>为什么不直接复用 {@code PostconditionRule}：规则的动作标识来自路径。
 * 复用领域类型会让请求体必须携带一个会被忽略的 {@code actionId}，
 * 调用方填了却无效，是难以察觉的陷阱。
 *
 * @param stateKey 业务状态键
 * @param expectedValue 期望值；为空时只要求状态存在
 * @param requirePresent 是否要求状态必须存在
 * @param compensationAction 校验失败时的补偿动作
 */
public record PostconditionRuleRequest(
    String stateKey,
    String expectedValue,
    boolean requirePresent,
    String compensationAction) {}
