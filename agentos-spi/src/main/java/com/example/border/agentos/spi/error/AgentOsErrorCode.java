// d:\myproject\agentos-platform\agentos-spi\src\main\java\com\example\border\agentos\spi\error\AgentOsErrorCode.java
package com.example.border.agentos.spi.error;

/**
 * AgentOS 统一错误码。
 *
 * <p>为什么集中定义：错误码是前后端的共同契约。散落在各层的字符串常量
 * 会让前端无法可靠地做本地化与分支提示，也让「未授权被降级成参数错误」
 * 这类语义漂移无从发现。
 *
 * <p>每个错误码自带 HTTP 状态与默认消息：状态码由契约决定，不由调用点临时决定。
 */
public enum AgentOsErrorCode {

  /** 任务描述为空。 */
  TASK_REQUIRED(400, "任务描述不能为空"),

  /** Workspace 为空。 */
  WORKSPACE_REQUIRED(400, "Workspace 不能为空"),

  /** 请求体缺失或字段格式非法。 */
  INVALID_REQUEST(400, "请求参数非法"),

  /** MCP 工具名不在标准工具集合内。 */
  UNKNOWN_MCP_TOOL(400, "未知 MCP 工具"),

  /** 当前主体没有该操作的授权。 */
  UNAUTHORIZED(403, "无权执行该操作"),

  /** 前置条件不满足。 */
  PRECONDITION_FAILED(409, "前置条件不满足"),

  /** 幂等键已被使用。 */
  IDEMPOTENCY_CONFLICT(409, "幂等键重复，操作已执行过"),

  /** 业务规则拒绝。 */
  RULE_VIOLATED(422, "业务规则拒绝该操作"),

  /** 上游内部错误。 */
  UPSTREAM_FAILURE(502, "上游平台调用失败"),

  /** 制品版本不存在。 */
  RELEASE_VERSION_NOT_FOUND(404, "制品版本不存在"),

  /** 同一制品版本号重复登记。 */
  RELEASE_VERSION_CONFLICT(409, "制品版本已存在，版本不可覆盖"),

  /** 并发发布冲突。 */
  RELEASE_CONFLICT(409, "发布冲突，请稍后重试"),

  /** 没有可回滚的历史版本。 */
  RELEASE_NOTHING_TO_ROLLBACK(409, "没有可回滚的历史版本"),

  /** 动作已执行，但回查业务状态未通过校验。 */
  POSTCONDITION_UNVERIFIED(422, "动作已执行，但业务状态回查未通过"),

  /** 审批单不存在（含已在远端账本中查不到）。 */
  APPROVAL_NOT_FOUND(404, "审批单不存在"),

  /** 审批尚未通过，外部系统不得被调用。 */
  APPROVAL_NOT_APPROVED(409, "审批尚未通过"),

  /** 通用资源不存在（非制品语义）。 */
  RESOURCE_NOT_FOUND(404, "资源不存在"),

  /** 同一租户下连接器标识重复登记。 */
  CONNECTOR_CONFLICT(409, "连接器已存在，标识不可重复登记"),

  /** 连接器不存在。 */
  CONNECTOR_NOT_FOUND(404, "连接器不存在");

  private final int httpStatus;
  private final String defaultMessage;

  AgentOsErrorCode(int httpStatus, String defaultMessage) {
    this.httpStatus = httpStatus;
    this.defaultMessage = defaultMessage;
  }

  /**
   * 返回对应的 HTTP 状态码。
   *
   * @return HTTP 状态码
   */
  public int httpStatus() {
    return httpStatus;
  }

  /**
   * 返回默认的可读消息。
   *
   * @return 默认消息
   */
  public String defaultMessage() {
    return defaultMessage;
  }
}
