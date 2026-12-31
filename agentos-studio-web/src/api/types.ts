// d:\myproject\agentos-platform\agentos-studio-web\src\api\types.ts

/** 后端统一错误响应。 */
export interface ErrorResponse {
  code: string;
  message: string;
}

/** 上下文对象。 */
export interface ContextObject {
  id: string;
  type: string;
  properties: Record<string, unknown>;
}

/** 上下文证据。 */
export interface ContextEvidence {
  subject: string;
  source: string;
  modelVersion: string;
}

/** 语义上下文响应。 */
export interface ContextResponse {
  workspaceId: string;
  modelVersion: string;
  generatedAt: string;
  stages: string[];
  objects: ContextObject[];
  rules: string[];
  evidence: ContextEvidence[];
}

/** MCP 调用响应。 */
export interface McpResponse {
  success: boolean;
  data: unknown;
}

/** Action 执行响应。 */
export interface ActionResponse {
  actionId: string;
  status: string;
  result: Record<string, unknown>;
}

/** 后置校验判定，与后端 PostconditionVerdict 保持一致。 */
export type PostconditionVerdict = 'VERIFIED' | 'MISMATCH' | 'ABSENT' | 'NOT_CONFIGURED';

/** 回查规则，与后端 PostconditionRule 保持一致。 */
export interface PostconditionRule {
  actionId: string;
  stateKey: string;
  expectedValue: string | null;
  requirePresent: boolean;
  compensationAction: string | null;
}

/** 制品类型，与后端 ArtifactKind 保持一致。 */
export type ArtifactKind = 'ONTOLOGY' | 'AGENT' | 'ACTION' | 'POLICY';

/** 发布环境，与后端 ReleaseEnvironment 保持一致。 */
export type ReleaseEnvironment = 'DEV' | 'STAGING' | 'PRODUCTION';

/** 制品版本。 */
export interface ArtifactVersion {
  artifactId: string;
  artifactKind: ArtifactKind;
  version: string;
  contentRef: string;
  description: string | null;
  createdAt: string;
}

/** 发布记录。 */
export interface ReleaseRecord {
  artifactId: string;
  version: string;
  environment: ReleaseEnvironment;
  canaryPercent: number;
  operator: string;
  rollback: boolean;
  releasedAt: string;
}

/** UI 组件类型白名单，与后端 UiComponentType 对应。 */
export type UiComponentType = 'TEXT' | 'TABLE' | 'CHOICE' | 'STATUS';

/**
 * UI 组件与表面。
 *
 * 为什么复用 SurfaceRenderer 的类型而不是再声明一遍：
 * 同一契约两处声明，迟早会漂移成「校验用的是一套、渲染用的是另一套」。
 */
export type { SurfaceComponent as UiComponent, Surface as UiSurface } from '../components/SurfaceRenderer';

/** 智能体能力描述。 */
export interface AgentCapabilityDescriptor {
  id: string;
  description: string;
}

/** 智能体技能。 */
export interface AgentSkill {
  id: string;
  description: string;
  inputSchema: string;
}

/** 智能体卡片，与后端 AgentCard 保持一致。 */
export interface AgentCard {
  name: string;
  description: string;
  version: string;
  capabilities: AgentCapabilityDescriptor[];
  skills: AgentSkill[];
}

/** 审计动作，与后端 AuditAction 枚举对应。 */
export type AuditAction =
  | 'DEFINITION_CHANGED'
  | 'AGENT_PUBLISHED'
  | 'AGENT_ROLLED_BACK'
  | 'AGENT_ARCHIVED'
  | 'AGENT_SHARED'
  | 'CREDENTIAL_CHANGED'
  | 'TOOL_INVOKED'
  | 'PERMISSION_DENIED'
  | 'RUN_SUCCEEDED'
  | 'RUN_FAILED'
  | 'CONFIG_CHANGED';

/** 审计事件，与后端 AuditEvent 保持一致。 */
export interface AuditEvent {
  tenantId: string;
  actor: string;
  action: AuditAction;
  target: string;
  result: string;
  detail: string;
  occurredAt: string;
}

/** 健康状态。 */
export interface HealthStatus {
  status: string;
  component: string;
  /** 当前认证模式说明；演示模式表示不校验 IdP 令牌。 */
  idpMode?: string;
}

/** 灰度路由结果，与后端 CanaryRouting 保持一致。 */
export interface CanaryRouting {
  artifactId: string;
  environment: ReleaseEnvironment;
  canaryVersion: string;
  stableVersion: string | null;
  canaryPercent: number;
  bucket: number;
  routedVersion: string;
  route: string;
}

/** 评估样本。 */
export interface EvalSample {
  sampleId: string;
  workspaceId: string;
  task: string;
  expectedKeyword?: string;
  parameters?: Record<string, unknown>;
}

/** 单样本评估结果。 */
export interface EvalSampleResult {
  sampleId: string;
  passed: boolean;
  actualSummary: string;
  errorCode: string | null;
  errorMessage: string | null;
}

/** 评估运行记录。 */
export interface EvalRunRecord {
  runId: string;
  tenantId: string;
  createdAt: string;
  total: number;
  passed: number;
  results: EvalSampleResult[];
  storageMode: string;
}

/** 统一评估看板（后端聚合，前端只展示）。 */
export interface EvaluationDashboard {
  tenantId: string;
  evalRunCount: number;
  totalSamples: number;
  passedSamples: number;
  passRate: number;
  telemetryByType: Record<string, number>;
  currentVersion: string | null;
  currentCanaryPercent: number | null;
}

/** FDE 现场画像。 */
export interface SiteProfile {
  siteId: string;
  customerName: string;
  environment: string;
  industry: string | null;
  notes: string | null;
}

/** FDE 遥测事件（只追加）。 */
export interface TelemetryEvent {
  eventType: string;
  target: string | null;
  detail: string | null;
  occurredAt: string | null;
}

/** 企业连接器（凭据只存引用名）。 */
export interface Connector {
  connectorId: string;
  kind: string;
  baseUri: string;
  credentialRef: string;
}

/** 连通性探测结果。 */
export interface ProbeResult {
  connectorId: string;
  reachable: boolean;
  statusCode: number | null;
  error: string | null;
}
