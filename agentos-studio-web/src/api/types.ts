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
