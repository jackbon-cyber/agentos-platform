// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ObservabilityPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ObservabilityPage } from './ObservabilityPage';
import { fetchHealth, searchAuditEvents } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, fetchHealth: vi.fn(), searchAuditEvents: vi.fn() };
});

const mockedHealth = vi.mocked(fetchHealth);
const mockedSearch = vi.mocked(searchAuditEvents);

describe('ObservabilityPage', () => {
  beforeEach(() => {
    mockedHealth.mockReset();
    mockedSearch.mockReset();
    mockedSearch.mockResolvedValue([]);
  });

  it('后端可达时展示 UP', async () => {
    mockedHealth.mockResolvedValue({ status: 'UP', component: 'agentos-app' });

    render(<ObservabilityPage />);

    await waitFor(() => {
      expect(screen.getByTestId('health-status')).toHaveTextContent('UP');
    });
  });

  it('后端不可达时明确显示不可达', async () => {
    mockedHealth.mockRejectedValue(
      Object.assign(new Error('连接失败'), { code: 'UPSTREAM_FAILURE' }),
    );

    render(<ObservabilityPage />);

    await waitFor(() => {
      expect(screen.getByTestId('health-status')).toHaveTextContent('不可达');
    });
    expect(screen.getByTestId('error-alert')).toBeInTheDocument();
  });
});
