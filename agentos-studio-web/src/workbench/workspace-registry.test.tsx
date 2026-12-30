// d:\myproject\agentos-platform\agentos-studio-web\src\workbench\workspace-registry.test.tsx
import { describe, expect, it } from 'vitest';
import { WORKSPACES, findWorkspace } from './workspace-registry';

describe('workspace-registry', () => {
  it('包含全部八个工作区', () => {
    expect(WORKSPACES).toHaveLength(8);
    expect(WORKSPACES.map((workspace) => workspace.label)).toEqual([
      'Ontology Studio',
      'Integration Hub',
      'Agent Studio',
      'Action Studio',
      'Evaluation Lab',
      'Governance Center',
      'Release Center',
      'Observability',
    ]);
  });

  it('key 唯一', () => {
    const keys = WORKSPACES.map((workspace) => workspace.key);
    expect(new Set(keys).size).toBe(keys.length);
  });

  it('每个不可用工作区都给出原因（阶段4/5接入后应无不可用工作区）', () => {
    const unavailable = WORKSPACES.filter(
      (workspace) => workspace.availability === 'UNAVAILABLE',
    );
    for (const workspace of unavailable) {
      expect(workspace.unavailableReason).toBeTruthy();
    }
    expect(findWorkspace('integration-hub')?.availability).toBe('AVAILABLE');
    expect(findWorkspace('evaluation-lab')?.availability).toBe('AVAILABLE');
  });

  it('按 key 查找', () => {
    expect(findWorkspace('release-center')?.label).toBe('Release Center');
    expect(findWorkspace('nonexistent')).toBeUndefined();
  });
});
