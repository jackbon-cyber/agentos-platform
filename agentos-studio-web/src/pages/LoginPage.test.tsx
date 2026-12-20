// d:\myproject\agentos-platform\agentos-studio-web\src\pages\LoginPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { LoginPage } from './LoginPage';
import { fetchHealth, login } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, login: vi.fn(), fetchHealth: vi.fn() };
});

const mockedLogin = vi.mocked(login);
const mockedHealth = vi.mocked(fetchHealth);

describe('LoginPage', () => {
  beforeEach(() => {
    mockedLogin.mockReset();
    mockedHealth.mockReset();
  });

  it('演示模式下显式提示不校验令牌', async () => {
    mockedHealth.mockResolvedValue({
      status: 'UP',
      component: 'agentos-app',
      idpMode: 'DEMO（不校验 IdP 令牌，仅用于本地运行）',
    });

    render(<LoginPage onLoggedIn={vi.fn()} />);

    // 关键：演示模式必须可见，否则会被误认为已通过真实身份校验。
    await waitFor(() => {
      expect(screen.getByTestId('demo-mode-warning')).toBeInTheDocument();
    });
  });

  it('OIDC 模式下不显示演示提示', async () => {
    mockedHealth.mockResolvedValue({ status: 'UP', component: 'agentos-app', idpMode: 'OIDC' });

    render(<LoginPage onLoggedIn={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByText(/认证模式：OIDC/)).toBeInTheDocument();
    });
    expect(screen.queryByTestId('demo-mode-warning')).not.toBeInTheDocument();
  });

  it('登录成功后回调会话信息', async () => {
    mockedHealth.mockResolvedValue({ status: 'UP', component: 'agentos-app', idpMode: 'OIDC' });
    mockedLogin.mockResolvedValue({
      token: 'session-token',
      userId: 'user-1',
      workspaceId: 'ws-a',
      role: 'OPERATOR',
      expiresAt: '2026-12-20T11:00:00Z',
      header: 'X-AgentOS-Session',
    });
    const onLoggedIn = vi.fn();

    render(<LoginPage onLoggedIn={onLoggedIn} />);
    await userEvent.click(screen.getByRole('button', { name: /登\s*录/ }));

    await waitFor(() => {
      expect(onLoggedIn).toHaveBeenCalledWith(
        expect.objectContaining({ workspaceId: 'ws-a' }),
      );
    });
  });

  it('登录失败时展示错误且不回调', async () => {
    mockedHealth.mockResolvedValue({ status: 'UP', component: 'agentos-app', idpMode: 'OIDC' });
    mockedLogin.mockRejectedValue(
      Object.assign(new Error('登录失败'), { code: 'UNAUTHORIZED' }),
    );
    const onLoggedIn = vi.fn();

    render(<LoginPage onLoggedIn={onLoggedIn} />);
    await userEvent.click(screen.getByRole('button', { name: /登\s*录/ }));

    await waitFor(() => {
      expect(screen.getByTestId('error-alert')).toBeInTheDocument();
    });
    expect(onLoggedIn).not.toHaveBeenCalled();
  });
});
