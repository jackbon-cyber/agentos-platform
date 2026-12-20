// d:\myproject\agentos-platform\agentos-studio-web\src\workbench\Workbench.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { Workbench } from './Workbench';
import { fetchHealth } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, fetchHealth: vi.fn() };
});

const mockedHealth = vi.mocked(fetchHealth);

describe('Workbench', () => {
  beforeEach(() => {
    mockedHealth.mockReset();
    mockedHealth.mockResolvedValue({ status: 'UP', component: 'agentos-app' });
  });

  function renderWorkbench() {
    return render(
      <Workbench userId="demo-user" workspaceId="ws-a" onLoggedOut={() => {}} />,
    );
  }

  it('导航列出八个工作区', async () => {
    renderWorkbench();

    for (const label of [
      'Ontology Studio',
      'Integration Hub',
      'Agent Studio',
      'Action Studio',
      'Evaluation Lab',
      'Governance Center',
      'Release Center',
      'Observability',
    ]) {
      expect(screen.getByRole('menuitem', { name: new RegExp(label) })).toBeInTheDocument();
    }
  });

  it('切换工作区时只渲染对应内容', async () => {
    renderWorkbench();

    await userEvent.click(screen.getByRole('menuitem', { name: /Governance Center/ }));

    expect(screen.getByTestId('workspace-governance-center')).toBeInTheDocument();
    expect(screen.queryByTestId('workspace-release-center')).not.toBeInTheDocument();
  });

  it('不可用工作区显示原因且不渲染数据表格', async () => {
    renderWorkbench();

    await userEvent.click(screen.getByRole('menuitem', { name: /Integration Hub/ }));

    expect(await screen.findByTestId('workspace-unavailable')).toBeInTheDocument();
    // 为何断言没有表格：用示例数据填满界面会让人以为功能已存在。
    expect(document.querySelector('table')).toBeNull();
  });

  it('后端可达时页头显示正常', async () => {
    renderWorkbench();

    await waitFor(() => {
      expect(screen.getByTestId('backend-health')).toHaveTextContent('后端 正常');
    });
  });

  it('后端不可达时页头显示不可达而不是空白', async () => {
    mockedHealth.mockRejectedValue(
      Object.assign(new Error('连接失败'), { code: 'UPSTREAM_FAILURE' }),
    );

    renderWorkbench();

    await waitFor(() => {
      expect(screen.getByTestId('backend-health')).toHaveTextContent('后端 不可达');
    });
  });
});
