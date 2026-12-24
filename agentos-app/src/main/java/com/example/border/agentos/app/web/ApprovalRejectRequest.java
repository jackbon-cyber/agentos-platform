// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\ApprovalRejectRequest.java
package com.example.border.agentos.app.web;

/**
 * 拒绝审批单请求体。
 *
 * <p>为什么只带理由：审批人取自会话操作者，拒绝人不得由请求体伪造；
 * 理由是审批留痕的必填项，缺失时在适配层直接拒绝。
 *
 * @param reason 拒绝理由；不可为空
 */
public record ApprovalRejectRequest(String reason) {}
