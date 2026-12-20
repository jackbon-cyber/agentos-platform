// d:\myproject\agentos-platform\agentos-studio-web\src\pages\AgentStudioPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AgentStudioPage } from './AgentStudioPage';
import { listAgentCards } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, listAgentCards: vi.fn() };
});

const mockedCards = vi.mocked(listAgentCards);

describe('AgentStudioPage', () => {
  beforeEach(() => {
    mockedCards.mockReset();
  });

  it('展示智能体名称与技能数', async () => {
    mockedCards.mockResolvedValue([
      {
        name: 'ontology-agent',
        description: '本体语义智能体',
        version: '1.0.0',
        capabilities: [{ id: 'semantic-bridge', description: '语义桥' }],
        skills: [
          { id: 'context', description: '构建上下文', inputSchema: 'ContextInput' },
          { id: 'mcp', description: '调用工具', inputSchema: 'McpInput' },
        ],
      },
    ]);

    render(<AgentStudioPage />);

    await waitFor(() => {
      expect(screen.getByText('ontology-agent')).toBeInTheDocument();
    });
    expect(screen.getByText('semantic-bridge')).toBeInTheDocument();
    expect(screen.getByText('2')).toBeInTheDocument();
  });

  it('失败时展示错误码', async () => {
    mockedCards.mockRejectedValue(
      Object.assign(new Error('上游失败'), { code: 'UPSTREAM_FAILURE' }),
    );

    render(<AgentStudioPage />);

    await waitFor(() => {
      expect(screen.getByTestId('error-alert')).toBeInTheDocument();
    });
    expect(screen.getByText('UPSTREAM_FAILURE')).toBeInTheDocument();
  });
});
