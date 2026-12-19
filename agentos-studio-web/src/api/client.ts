// d:\myproject\agentos-platform\agentos-studio-web\src\api\client.ts
import type {
  ActionResponse,
  ContextResponse,
  ErrorResponse,
  McpResponse,
} from './types';

/** 后端基地址；可通过 VITE 环境变量覆盖。 */
const BASE_URL = import.meta.env?.VITE_API_BASE_URL ?? 'http://localhost:8082';

/** 错误码到可读消息的本地化表。 */
const ERROR_MESSAGES: Record<string, string> = {
  TASK_REQUIRED: '任务描述不能为空',
  WORKSPACE_REQUIRED: 'Workspace 不能为空',
  INVALID_REQUEST: '请求参数非法',
  UNKNOWN_MCP_TOOL: '未知 MCP 工具',
  UNAUTHORIZED: '无权执行该操作',
  PRECONDITION_FAILED: '前置条件不满足',
  IDEMPOTENCY_CONFLICT: '该操作已执行过（幂等键重复）',
  RULE_VIOLATED: '业务规则拒绝该操作',
  UPSTREAM_FAILURE: '上游平台调用失败',
};

/** 桥接层调用错误。 */
export class BridgeApiError extends Error {
  readonly code: string;

  constructor(code: string, message: string) {
    super(message);
    this.name = 'BridgeApiError';
    this.code = code;
  }
}

/**
 * 把错误码转成可读消息。
 *
 * 为什么要本地化：后端返回的是稳定的机器码，
 * 直接展示给用户会是 `IDEMPOTENCY_CONFLICT` 这种无法理解的字符串。
 */
export function toReadableMessage(code: string, fallback?: string): string {
  return ERROR_MESSAGES[code] ?? fallback ?? `未知错误（${code}）`;
}

async function postJson<T>(path: string, body: unknown): Promise<T> {
  const response = await fetch(`${BASE_URL}${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });

  if (!response.ok) {
    let payload: ErrorResponse | undefined;
    try {
      payload = (await response.json()) as ErrorResponse;
    } catch {
      payload = undefined;
    }
    const code = payload?.code ?? 'UNKNOWN';
    throw new BridgeApiError(code, toReadableMessage(code, payload?.message));
  }

  return (await response.json()) as T;
}

/** 构建语义上下文。 */
export function buildContext(input: {
  tenantId: string;
  workspaceId: string;
  task: string;
}): Promise<ContextResponse> {
  return postJson<ContextResponse>('/api/agentos/bridge/context', {
    ...input,
    parameters: {},
  });
}

/** 调用 MCP 工具。 */
export function callMcp(input: {
  tenantId: string;
  tool: string;
  args: Record<string, unknown>;
}): Promise<McpResponse> {
  return postJson<McpResponse>('/api/agentos/bridge/mcp', {
    tenantId: input.tenantId,
    tool: input.tool,
    arguments: input.args,
  });
}

/** 执行 Action。 */
export function executeAction(input: {
  tenantId: string;
  actionId: string;
  idempotencyKey: string;
  parameters: Record<string, unknown>;
}): Promise<ActionResponse> {
  return postJson<ActionResponse>('/api/agentos/bridge/action', input);
}
