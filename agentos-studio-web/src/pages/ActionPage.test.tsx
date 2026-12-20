// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ActionPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ActionPage } from './ActionPage';
import { executeAction, listPostconditionRules, savePostconditionRule } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return {
    ...actual,
    executeAction: vi.fn(),
    listPostconditionRules: vi.fn(),
    savePostconditionRule: vi.fn(),
  };
});

const mockedExecuteAction = vi.mocked(executeAction);
const mockedListRules = vi.mocked(listPostconditionRules);
const mockedSaveRule = vi.mocked(savePostconditionRule);

describe('ActionPage', () => {
  beforeEach(() => {
    mockedExecuteAction.mockReset();
    mockedListRules.mockReset();
    mockedSaveRule.mockReset();
    mockedListRules.mockResolvedValue([]);
  });

  it('成功时展示执行状态与后置校验结论', async () => {
    mockedExecuteAction.mockResolvedValue({
      actionId: 'ChangeLevel',
      status: 'EXECUTED',
      result: { outcome: 'OK', postcondition_verdict: 'VERIFIED' },
    });

    render(<ActionPage />);
    await userEvent.click(screen.getByRole('button', { name: /执\s*行/ }));

    await waitFor(() => {
      expect(screen.getByTestId('action-success')).toBeInTheDocument();
    });
    expect(screen.getByText('EXECUTED')).toBeInTheDocument();
    expect(screen.getByTestId('postcondition-verdict')).toHaveTextContent('VERIFIED');
  });

  it('未配置规则时结论标记为 NOT_CONFIGURED 而不是通过', async () => {
    mockedExecuteAction.mockResolvedValue({
      actionId: 'ChangeLevel',
      status: 'EXECUTED',
      result: { outcome: 'OK', postcondition_verdict: 'NOT_CONFIGURED' },
    });

    render(<ActionPage />);
    await userEvent.click(screen.getByRole('button', { name: /执\s*行/ }));

    // 关键：动作成功但未校验，不能显示成已验证。
    await waitFor(() => {
      expect(screen.getByTestId('postcondition-verdict')).toHaveTextContent('NOT_CONFIGURED');
    });
  });

  it('失败时展示原因且绝不展示成功标记', async () => {
    mockedExecuteAction.mockRejectedValue(
      Object.assign(new Error('该操作已执行过'), { code: 'IDEMPOTENCY_CONFLICT' }),
    );

    render(<ActionPage />);
    await userEvent.click(screen.getByRole('button', { name: /执\s*行/ }));

    await waitFor(() => {
      expect(screen.getByTestId('error-alert')).toBeInTheDocument();
    });
    expect(screen.getByText('IDEMPOTENCY_CONFLICT')).toBeInTheDocument();
    // 为何断言不存在：把失败渲染成成功会让操作者误以为业务已生效。
    expect(screen.queryByTestId('action-success')).not.toBeInTheDocument();
  });

  it('回查未通过时展示 POSTCONDITION_UNVERIFIED', async () => {
    mockedExecuteAction.mockRejectedValue(
      Object.assign(new Error('回查未通过'), { code: 'POSTCONDITION_UNVERIFIED' }),
    );

    render(<ActionPage />);
    await userEvent.click(screen.getByRole('button', { name: /执\s*行/ }));

    await waitFor(() => {
      expect(screen.getByText('POSTCONDITION_UNVERIFIED')).toBeInTheDocument();
    });
    expect(screen.queryByTestId('action-success')).not.toBeInTheDocument();
  });

  it('保存规则后列表刷新', async () => {
    mockedSaveRule.mockResolvedValue({
      actionId: 'ChangeLevel',
      stateKey: 'customer:C001:level',
      expectedValue: 'VIP',
      requirePresent: true,
      compensationAction: 'RevertLevel',
    });
    mockedListRules
      .mockResolvedValueOnce([])
      .mockResolvedValueOnce([
        {
          actionId: 'ChangeLevel',
          stateKey: 'customer:C001:level',
          expectedValue: 'VIP',
          requirePresent: true,
          compensationAction: 'RevertLevel',
        },
      ]);

    render(<ActionPage />);
    await userEvent.click(screen.getByRole('button', { name: '保存规则' }));

    await waitFor(() => {
      expect(mockedSaveRule).toHaveBeenCalledWith(
        'ChangeLevel',
        expect.objectContaining({ stateKey: 'customer:C001:level', expectedValue: 'VIP' }),
      );
    });
    await waitFor(() => {
      expect(screen.getByText('customer:C001:level')).toBeInTheDocument();
    });
  });
});
