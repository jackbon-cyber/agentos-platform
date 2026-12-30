// d:\myproject\agentos-platform\agentos-studio-web\src\pages\EvaluationLabPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { EvaluationLabPage } from './EvaluationLabPage';
import { listEvalRuns, runEvaluation } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, listEvalRuns: vi.fn(), runEvaluation: vi.fn() };
});

const mockedList = vi.mocked(listEvalRuns);
const mockedRun = vi.mocked(runEvaluation);

describe('EvaluationLabPage', () => {
  beforeEach(() => {
    mockedList.mockReset();
    mockedRun.mockReset();
    mockedList.mockResolvedValue([]);
  });

  it('运行评估后展示通过数与明细', async () => {
    mockedRun.mockResolvedValue({
      runId: 'run-1',
      tenantId: 'tenant-a',
      createdAt: '2026-12-30T00:00:00Z',
      total: 1,
      passed: 1,
      results: [{ sampleId: 'browser-sample-1', passed: true, actualSummary: 'ws-a 高风险', errorCode: null, errorMessage: null }],
      storageMode: 'in-memory',
    });
    render(<EvaluationLabPage />);
    await userEvent.click(await screen.findByRole('button', { name: /运行评估/ }));
    await waitFor(() => expect(screen.getByTestId('eval-current-run')).toBeInTheDocument());
    expect(screen.getByText(/通过 1\/1/)).toBeInTheDocument();
  });

  it('评估失败时展示错误码', async () => {
    mockedRun.mockRejectedValue(Object.assign(new Error('请求参数非法'), { code: 'INVALID_REQUEST' }));
    render(<EvaluationLabPage />);
    await userEvent.click(await screen.findByRole('button', { name: /运行评估/ }));
    await waitFor(() => expect(screen.getByTestId('error-alert')).toBeInTheDocument());
    expect(screen.getByText('INVALID_REQUEST')).toBeInTheDocument();
  });
});
