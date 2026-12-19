// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ActionPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ActionPage } from './ActionPage';
import { executeAction } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, executeAction: vi.fn() };
});

const mockedExecuteAction = vi.mocked(executeAction);

describe('ActionPage', () => {
  beforeEach(() => {
    mockedExecuteAction.mockReset();
  });

  it('成功时展示执行状态', async () => {
    mockedExecuteAction.mockResolvedValue({
      actionId: 'ChangeLevel',
      status: 'EXECUTED',
      result: { outcome: 'OK' },
    });

    render(<ActionPage />);
    await userEvent.click(screen.getByRole('button', { name: /执\s*行/ }));

    await waitFor(() => {
      expect(screen.getByTestId('action-success')).toBeInTheDocument();
    });
    expect(screen.getByText('EXECUTED')).toBeInTheDocument();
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
});
