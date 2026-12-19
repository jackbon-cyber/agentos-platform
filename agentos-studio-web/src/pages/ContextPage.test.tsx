// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ContextPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ContextPage } from './ContextPage';
import { buildContext } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, buildContext: vi.fn() };
});

const mockedBuildContext = vi.mocked(buildContext);

describe('ContextPage', () => {
  beforeEach(() => {
    mockedBuildContext.mockReset();
  });

  it('成功时渲染对象、规则与证据', async () => {
    mockedBuildContext.mockResolvedValue({
      workspaceId: 'ws-a',
      modelVersion: 'ontology-v3',
      generatedAt: '2026-12-19T08:00:00Z',
      stages: ['TASK_ANALYSIS', 'PERMISSION_FILTERING'],
      objects: [{ id: 'C001', type: 'Customer', properties: { credit_level: 'LOW' } }],
      rules: ['high_risk'],
      evidence: [{ subject: 'Customer:C001', source: 'high_risk@v1', modelVersion: 'ontology-v3' }],
    });

    render(<ContextPage />);
    await userEvent.click(screen.getByRole('button', { name: '构建上下文' }));

    await waitFor(() => {
      expect(screen.getByText('C001')).toBeInTheDocument();
    });
    expect(screen.getByText('high_risk')).toBeInTheDocument();
    expect(screen.getByText('Customer:C001')).toBeInTheDocument();
    expect(screen.getByText('PERMISSION_FILTERING')).toBeInTheDocument();
  });

  it('失败时渲染错误码与可读消息，且不渲染对象表', async () => {
    mockedBuildContext.mockRejectedValue(
      Object.assign(new Error('任务描述不能为空'), { code: 'TASK_REQUIRED' }),
    );

    render(<ContextPage />);
    await userEvent.click(screen.getByRole('button', { name: '构建上下文' }));

    await waitFor(() => {
      expect(screen.getByTestId('error-alert')).toBeInTheDocument();
    });
    expect(screen.getByText('TASK_REQUIRED')).toBeInTheDocument();
    expect(screen.queryByTestId('object-table')).not.toBeInTheDocument();
  });
});
