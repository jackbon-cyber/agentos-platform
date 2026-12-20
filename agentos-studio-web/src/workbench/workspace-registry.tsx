// d:\myproject\agentos-platform\agentos-studio-web\src\workbench\workspace-registry.tsx
import type { ReactNode } from 'react';
import { ActionStudioPage } from '../pages/ActionStudioPage';
import { AgentStudioPage } from '../pages/AgentStudioPage';
import { GovernanceCenterPage } from '../pages/GovernanceCenterPage';
import { IntegrationHubPage } from '../pages/IntegrationHubPage';
import { EvaluationLabPage } from '../pages/EvaluationLabPage';
import { ObservabilityPage } from '../pages/ObservabilityPage';
import { OntologyStudioPage } from '../pages/OntologyStudioPage';
import { ReleasePage } from '../pages/ReleasePage';

/**
 * 工作区可用性。
 *
 * 为什么把「不可用」也建成一等状态：
 * 隐藏未接入的工作区会让人以为平台只有六个工作区，
 * 从而在别处重复造一个半成品。
 */
export type WorkspaceAvailability = 'AVAILABLE' | 'UNAVAILABLE';

/** 一个工作区的定义。 */
export interface WorkspaceDefinition {
  /** 稳定标识，用于导航选中态与测试。 */
  key: string;
  /** 展示名称。 */
  label: string;
  /** 该工作区当前能否真正工作。 */
  availability: WorkspaceAvailability;
  /** 不可用时的原因与所需端点；可用时为空。 */
  unavailableReason?: string;
  /** 一句话说明这个工作区负责什么。 */
  summary: string;
  /** 内容渲染。 */
  render: () => ReactNode;
}

/**
 * 八个工作区的唯一注册表。
 *
 * 为什么集中成一张表：新增工作区只需加一项，导航与内容区自动同步；
 * 若在外壳里写分支，就会出现「菜单里有、内容区忘了加」的漂移。
 *
 * 顺序与评估报告一致，便于与架构文档对照。
 */
export const WORKSPACES: WorkspaceDefinition[] = [
  {
    key: 'ontology-studio',
    label: 'Ontology Studio',
    availability: 'AVAILABLE',
    summary: '本体语义上下文、MCP 工具调用，以及本体制品的版本与发布。',
    render: () => <OntologyStudioPage />,
  },
  {
    key: 'integration-hub',
    label: 'Integration Hub',
    availability: 'UNAVAILABLE',
    unavailableReason:
      '后端尚未提供连接器注册与数据映射端点（当前只有 JDBC / REST / CSV 连接器实现，没有管理 API）。',
    summary: '连接器注册、字段映射、身份画像。',
    render: () => <IntegrationHubPage />,
  },
  {
    key: 'agent-studio',
    label: 'Agent Studio',
    availability: 'AVAILABLE',
    summary: '智能体卡片、能力与技能清单。',
    render: () => <AgentStudioPage />,
  },
  {
    key: 'action-studio',
    label: 'Action Studio',
    availability: 'AVAILABLE',
    summary: 'Action 执行、前置校验链与 UI 表面校验。',
    render: () => <ActionStudioPage />,
  },
  {
    key: 'evaluation-lab',
    label: 'Evaluation Lab',
    availability: 'UNAVAILABLE',
    unavailableReason: '后端尚未提供评测用例执行与回归分析的端点。',
    summary: '用例执行、回归分析、评测基准。',
    render: () => <EvaluationLabPage />,
  },
  {
    key: 'governance-center',
    label: 'Governance Center',
    availability: 'AVAILABLE',
    summary: '审计检索：谁、在何时、对什么、做了什么。',
    render: () => <GovernanceCenterPage />,
  },
  {
    key: 'release-center',
    label: 'Release Center',
    availability: 'AVAILABLE',
    summary: '制品版本、环境发布、灰度与回滚。',
    render: () => <ReleasePage />,
  },
  {
    key: 'observability',
    label: 'Observability',
    availability: 'AVAILABLE',
    summary: '后端健康状态与最近业务事件。',
    render: () => <ObservabilityPage />,
  },
];

/** 按 key 查找工作区。 */
export function findWorkspace(key: string): WorkspaceDefinition | undefined {
  return WORKSPACES.find((workspace) => workspace.key === key);
}
