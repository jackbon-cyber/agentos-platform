// d:\myproject\agentos-platform\agentos-studio-web\src\pages\IntegrationHubPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { IntegrationHubPage } from './IntegrationHubPage';
import { listConnectors, probeConnector, registerConnector } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return {
    ...actual,
    listConnectors: vi.fn(),
    probeConnector: vi.fn(),
    registerConnector: vi.fn(),
    deleteConnector: vi.fn(),
  };
});

const mockedList = vi.mocked(listConnectors);
const mockedProbe = vi.mocked(probeConnector);
const mockedRegister = vi.mocked(registerConnector);

const connector = {
  connectorId: 'customer-rest',
  kind: 'REST',
  baseUri: 'http://localhost:8082/api/agentos/health',
  credentialRef: 'vault-ref/customer-order',
};

describe('IntegrationHubPage', () => {
  beforeEach(() => {
    mockedList.mockReset();
    mockedProbe.mockReset();
    mockedRegister.mockReset();
    mockedList.mockResolvedValue([connector]);
  });

  it('连通性成功时展示可达状态码', async () => {
    mockedProbe.mockResolvedValue({ connectorId: 'customer-rest', reachable: true, statusCode: 200, error: null });
    render(<IntegrationHubPage />);
    await userEvent.click(await screen.findByRole('button', { name: /测试连通性/ }));
    await waitFor(() => expect(screen.getByText(/可达 200/)).toBeInTheDocument());
  });

  it('明文密钥被后端拒绝时展示错误码', async () => {
    mockedRegister.mockRejectedValue(Object.assign(new Error('疑似明文密钥'), { code: 'INVALID_REQUEST' }));
    render(<IntegrationHubPage />);
    await userEvent.click(await screen.findByRole('button', { name: /^登 记$/ }));
    await waitFor(() => expect(screen.getByTestId('error-alert')).toBeInTheDocument());
  });
});
