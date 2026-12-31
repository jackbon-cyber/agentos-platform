// d:\myproject\agentos-platform\agentos-studio-web\src\api\client.ts
import type {
  ActionResponse,
  AgentCard,
  ArtifactKind,
  ArtifactVersion,
  AuditEvent,
  CanaryRouting,
  Connector,
  ContextResponse,
  ErrorResponse,
  EvalRunRecord,
  EvalSample,
  EvaluationDashboard,
  HealthStatus,
  McpResponse,
  PostconditionRule,
  ProbeResult,
  ReleaseEnvironment,
  ReleaseRecord,
  SiteProfile,
  TelemetryEvent,
  UiSurface,
} from './types';

/** 后端基地址；可通过 VITE 环境变量覆盖。 */
const BASE_URL = import.meta.env?.VITE_API_BASE_URL ?? 'http://localhost:8082';

/** 会话令牌请求头，与后端 SessionTenantFilter 保持一致。 */
const SESSION_HEADER = 'X-AgentOS-Session';

/** 会话存储键。 */
const SESSION_STORAGE_KEY = 'agentos.session';

/** 当前会话令牌；未登录时为 undefined。 */
let sessionToken: string | undefined =
  globalThis.localStorage?.getItem(SESSION_STORAGE_KEY) ?? undefined;

/** 设置会话令牌。 */
export function setSessionToken(token: string | undefined): void {
  sessionToken = token;
  if (token) {
    globalThis.localStorage?.setItem(SESSION_STORAGE_KEY, token);
  } else {
    globalThis.localStorage?.removeItem(SESSION_STORAGE_KEY);
  }
}

/** 当前会话令牌。 */
export function getSessionToken(): string | undefined {
  return sessionToken;
}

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
  RELEASE_VERSION_NOT_FOUND: '制品版本不存在',
  RELEASE_VERSION_CONFLICT: '该版本已登记，版本内容不可覆盖',
  RELEASE_CONFLICT: '发布冲突，请稍后重试',
  RELEASE_NOTHING_TO_ROLLBACK: '没有可回滚的历史版本',
  POSTCONDITION_UNVERIFIED: '动作已执行，但业务状态回查未通过',
  RESOURCE_NOT_FOUND: '资源不存在',
  CONNECTOR_CONFLICT: '连接器已存在，标识不可重复登记',
  CONNECTOR_NOT_FOUND: '连接器不存在',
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

async function requestJson<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {};
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (sessionToken) {
    headers[SESSION_HEADER] = sessionToken;
  }

  const response = await fetch(`${BASE_URL}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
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

  // 204（从未发布）没有响应体，必须单独处理，否则 json() 会抛错。
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

async function postJson<T>(path: string, body: unknown): Promise<T> {
  return requestJson<T>('POST', path, body);
}

async function getJson<T>(path: string): Promise<T> {
  return requestJson<T>('GET', path);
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

/** 登录结果。 */
export interface LoginResponse {
  token: string;
  userId: string;
  workspaceId: string;
  role: string;
  expiresAt: string;
  header: string;
}

/**
 * 登录并保存会话令牌。
 *
 * 为什么在这里保存：令牌是所有后续请求的前提，
 * 若由调用方各自保存，很容易出现某个页面忘记带令牌而静默失败。
 */
export async function login(userId: string, idpToken: string): Promise<LoginResponse> {
  const response = await postJson<LoginResponse>('/api/agentos/auth/login', {
    userId,
    idpToken,
  });
  setSessionToken(response.token);
  return response;
}

/** 登出并清除本地令牌。 */
export async function logout(token: string): Promise<void> {
  await postJson<void>('/api/agentos/auth/logout', { token });
  setSessionToken(undefined);
}

/** 登记制品版本。 */
export function registerArtifactVersion(input: {
  artifactId: string;
  artifactKind: ArtifactKind;
  version: string;
  contentRef: string;
  description?: string;
}): Promise<ArtifactVersion> {
  return postJson<ArtifactVersion>('/api/agentos/releases/versions', input);
}

/** 列出制品版本。 */
export function listArtifactVersions(artifactId: string): Promise<ArtifactVersion[]> {
  return getJson<ArtifactVersion[]>(
    `/api/agentos/releases/versions?artifactId=${encodeURIComponent(artifactId)}`,
  );
}

/** 发布版本到环境。 */
export function releaseArtifact(input: {
  artifactId: string;
  version: string;
  environment: ReleaseEnvironment;
  canaryPercent?: number;
}): Promise<ReleaseRecord> {
  return postJson<ReleaseRecord>('/api/agentos/releases', input);
}

/** 查询某环境的生效版本；从未发布时返回 undefined。 */
export function currentRelease(
  artifactId: string,
  environment: ReleaseEnvironment,
): Promise<ReleaseRecord | undefined> {
  return getJson<ReleaseRecord | undefined>(
    `/api/agentos/releases/current?artifactId=${encodeURIComponent(artifactId)}` +
      `&environment=${environment}`,
  );
}

/** 查询发布历史（最新在前）。 */
export function releaseHistory(
  artifactId: string,
  environment: ReleaseEnvironment,
): Promise<ReleaseRecord[]> {
  return getJson<ReleaseRecord[]>(
    `/api/agentos/releases?artifactId=${encodeURIComponent(artifactId)}&environment=${environment}`,
  );
}

/** 回滚到上一生效版本。 */
export function rollbackRelease(
  artifactId: string,
  environment: ReleaseEnvironment,
): Promise<ReleaseRecord> {
  return postJson<ReleaseRecord>(
    `/api/agentos/releases/rollback?artifactId=${encodeURIComponent(artifactId)}` +
      `&environment=${environment}`,
    {},
  );
}

/** 列出已注册的智能体卡片。 */
export function listAgentCards(): Promise<AgentCard[]> {
  return getJson<AgentCard[]>('/api/agentos/a2a/agents');
}

/** 检索审计事件。 */
export function searchAuditEvents(filter: {
  action?: string;
  target?: string;
  from?: string;
  to?: string;
} = {}): Promise<AuditEvent[]> {
  const query = new URLSearchParams();
  if (filter.action) {
    query.set('action', filter.action);
  }
  if (filter.target) {
    query.set('target', filter.target);
  }
  if (filter.from) {
    query.set('from', filter.from);
  }
  if (filter.to) {
    query.set('to', filter.to);
  }
  const suffix = query.toString();
  return getJson<AuditEvent[]>(`/api/agentos/audit/events${suffix ? `?${suffix}` : ''}`);
}

/** 查询后端健康状态。 */
export function fetchHealth(): Promise<HealthStatus> {
  return getJson<HealthStatus>('/api/agentos/health');
}

/** UI 表面校验结果。 */
export interface UiSurfaceValidation {
  valid: boolean;
  issues: string[];
}

/** 列出当前租户的回查规则。 */
export function listPostconditionRules(): Promise<PostconditionRule[]> {
  return getJson<PostconditionRule[]>('/api/agentos/action-governance/postconditions');
}

/** 新增或更新一个动作的回查规则。 */
export function savePostconditionRule(
  actionId: string,
  rule: Omit<PostconditionRule, 'actionId'>,
): Promise<PostconditionRule> {
  return requestJson<PostconditionRule>(
    'PUT',
    `/api/agentos/action-governance/postconditions/${encodeURIComponent(actionId)}`,
    rule,
  );
}

/** 删除一个动作的回查规则。 */
export function deletePostconditionRule(actionId: string): Promise<void> {
  return requestJson<void>(
    'DELETE',
    `/api/agentos/action-governance/postconditions/${encodeURIComponent(actionId)}`,
    undefined,
  );
}

/** 校验一个 UI 表面。 */
export function validateUiSurface(surface: unknown): Promise<UiSurfaceValidation> {
  return postJson<UiSurfaceValidation>('/api/agentos/ui/surfaces/validate', surface);
}

/** 查询灰度路由（只读，同一主体稳定命中）。 */
export function getCanaryRouting(input: {
  artifactId: string;
  environment: ReleaseEnvironment;
  subjectKey: string;
}): Promise<CanaryRouting> {
  const query = new URLSearchParams({
    artifactId: input.artifactId,
    environment: input.environment,
    subjectKey: input.subjectKey,
  });
  return getJson<CanaryRouting>(`/api/agentos/releases/routing?${query.toString()}`);
}

/** 提交评估运行（经真实桥接链产出后按期望关键词判定）。 */
export function runEvaluation(samples: EvalSample[]): Promise<EvalRunRecord> {
  return postJson<EvalRunRecord>('/api/agentos/eval-lab/runs', { samples });
}

/** 列出本租户评估运行记录。 */
export function listEvalRuns(): Promise<EvalRunRecord[]> {
  return getJson<EvalRunRecord[]>('/api/agentos/eval-lab/runs');
}

/** 统一评估看板（评估汇总 + 遥测计数 + 当前发布/灰度）。 */
export function getEvaluationDashboard(
  artifactId?: string,
  environment?: string,
): Promise<EvaluationDashboard> {
  const params = new URLSearchParams();
  if (artifactId) params.set('artifactId', artifactId);
  if (environment) params.set('environment', environment);
  const suffix = params.toString() ? `?${params.toString()}` : '';
  return getJson<EvaluationDashboard>(`/api/agentos/evaluation/dashboard${suffix}`);
}

/** 登记/幂等更新 FDE 现场画像。 */
export function upsertSiteProfile(profile: SiteProfile): Promise<SiteProfile> {
  return postJson<SiteProfile>('/api/agentos/fde/site-profile', profile);
}

/** 列出本租户现场画像。 */
export function listSiteProfiles(): Promise<SiteProfile[]> {
  return getJson<SiteProfile[]>('/api/agentos/fde/site-profile');
}

/** 追加遥测事件（只追加）。 */
export function appendTelemetry(event: TelemetryEvent): Promise<TelemetryEvent> {
  return postJson<TelemetryEvent>('/api/agentos/fde/telemetry', event);
}

/** 检索本租户遥测。 */
export function listTelemetry(eventType?: string): Promise<TelemetryEvent[]> {
  const suffix = eventType ? `?eventType=${encodeURIComponent(eventType)}` : '';
  return getJson<TelemetryEvent[]>(`/api/agentos/fde/telemetry${suffix}`);
}

/** 登记连接器（credentialRef 只存引用名，禁止明文密钥）。 */
export function registerConnector(connector: Connector): Promise<Connector> {
  return postJson<Connector>('/api/agentos/integrations/connectors', connector);
}

/** 列出本租户连接器。 */
export function listConnectors(): Promise<Connector[]> {
  return getJson<Connector[]>('/api/agentos/integrations/connectors');
}

/** 注销连接器。 */
export function deleteConnector(connectorId: string): Promise<void> {
  return requestJson<void>(
    'DELETE',
    `/api/agentos/integrations/connectors/${encodeURIComponent(connectorId)}`,
    undefined,
  );
}

/** 真实 HTTP 连通性探测。 */
export function probeConnector(connectorId: string): Promise<ProbeResult> {
  return postJson<ProbeResult>(
    `/api/agentos/integrations/connectors/${encodeURIComponent(connectorId)}/probe`,
    {},
  );
}
