// d:\myproject\agentos-platform\agentos-studio-web\src\pages\GovernanceCenterPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { GovernanceCenterPage } from './GovernanceCenterPage';
import { searchAuditEvents } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, searchAuditEvents: vi.fn() };
});

const mockedSearch = vi.mocked(searchAuditEvents);

describe('GovernanceCenterPage', () => {
  beforeEach(() => {
    mockedSearch.mockReset();
  });

  it('展示审计事件', async () => {
    mockedSearch.mockResolvedValue([
      {
        tenantId: 'tenant-a',
        actor: 'demo-user',
        action: 'AGENT_PUBLISHED',
        target: 'customer-order',
        result: 'SUCCESS',
        detail: 'artifact=customer-order version=V1',
        occurredAt: '2026-12-20T00:00:00Z',
      },
    ]);

    render(<GovernanceCenterPage />);

    await waitFor(() => {
      expect(screen.getByText('AGENT_PUBLISHED')).toBeInTheDocument();
    });
    expect(screen.getByText('demo-user')).toBeInTheDocument();
  });

  it('失败时展示错误码而不是空表格冒充无记录', async () => {
    mockedSearch.mockRejectedValue(
      Object.assign(new Error('未登录'), { code: 'UNAUTHORIZED' }),
    );

    render(<GovernanceCenterPage />);

    await waitFor(() => {
      expect(screen.getByTestId('error-alert')).toBeInTheDocument();
    });
    expect(screen.getByText('UNAUTHORIZED')).toBeInTheDocument();
  });
});
