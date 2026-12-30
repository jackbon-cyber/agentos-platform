// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ReleasePage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ReleasePage } from './ReleasePage';
import {
  currentRelease,
  getCanaryRouting,
  listArtifactVersions,
  releaseArtifact,
  releaseHistory,
  rollbackRelease,
} from '../api/client';
import type { ReleaseRecord } from '../api/types';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return {
    ...actual,
    listArtifactVersions: vi.fn(),
    currentRelease: vi.fn(),
    getCanaryRouting: vi.fn(),
    releaseHistory: vi.fn(),
    releaseArtifact: vi.fn(),
    rollbackRelease: vi.fn(),
  };
});

const mockedVersions = vi.mocked(listArtifactVersions);
const mockedCurrent = vi.mocked(currentRelease);
const mockedHistory = vi.mocked(releaseHistory);
const mockedRelease = vi.mocked(releaseArtifact);
const mockedRollback = vi.mocked(rollbackRelease);
const mockedRouting = vi.mocked(getCanaryRouting);

function record(version: string, rollback = false): ReleaseRecord {
  return {
    artifactId: 'customer-order',
    version,
    environment: 'STAGING',
    canaryPercent: 100,
    operator: 'demo-user',
    rollback,
    releasedAt: '2026-12-20T00:00:00Z',
  };
}

describe('ReleasePage', () => {
  beforeEach(() => {
    mockedVersions.mockReset();
    mockedCurrent.mockReset();
    mockedHistory.mockReset();
    mockedRelease.mockReset();
    mockedRollback.mockReset();
    mockedRouting.mockReset();
    mockedVersions.mockResolvedValue([
      {
        artifactId: 'customer-order',
        artifactKind: 'ONTOLOGY',
        version: 'V1',
        contentRef: 'ref/V1',
        description: null,
        createdAt: '2026-12-20T00:00:00Z',
      },
    ]);
    mockedCurrent.mockResolvedValue(undefined);
    mockedHistory.mockResolvedValue([]);
  });

  it('没有生效版本时明确说明，而不是显示空白', async () => {
    render(<ReleasePage />);

    await waitFor(() => {
      expect(screen.getByTestId('no-current-release')).toBeInTheDocument();
    });
  });

  it('有生效版本时展示版本与灰度', async () => {
    mockedCurrent.mockResolvedValue({ ...record('V2'), canaryPercent: 20 });

    render(<ReleasePage />);

    await waitFor(() => {
      expect(screen.getByText('V2')).toBeInTheDocument();
    });
    expect(screen.getByText('灰度 20%')).toBeInTheDocument();
  });

  it('只有一个历史版本时回滚按钮被禁用', async () => {
    mockedHistory.mockResolvedValue([record('V1')]);

    render(<ReleasePage />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /回\s*滚/ })).toBeDisabled();
    });
  });

  it('点击回滚调用后端并刷新', async () => {
    mockedHistory.mockResolvedValue([record('V2'), record('V1')]);
    mockedRollback.mockResolvedValue(record('V1', true));

    render(<ReleasePage />);

    const button = await screen.findByRole('button', { name: /回\s*滚/ });
    await waitFor(() => expect(button).toBeEnabled());
    await userEvent.click(button);

    await waitFor(() => expect(mockedRollback).toHaveBeenCalledWith('customer-order', 'STAGING'));
  });

  it('发布失败时展示错误码', async () => {
    mockedVersions.mockResolvedValue([
      {
        artifactId: 'customer-order',
        artifactKind: 'ONTOLOGY',
        version: 'V1',
        contentRef: 'ref/V1',
        description: null,
        createdAt: '2026-12-20T00:00:00Z',
      },
    ]);
    mockedRelease.mockRejectedValue(
      Object.assign(new Error('制品版本不存在'), { code: 'RELEASE_VERSION_NOT_FOUND' }),
    );

    render(<ReleasePage />);

    // antd 的 Select 不把 aria-label 透传到可聚焦元素，故用组合框角色定位。
    const selector = await screen.findByRole('combobox', { name: '发布版本' });
    await userEvent.click(selector);
    await userEvent.click(await screen.findByTitle('V1（ONTOLOGY）'));
    const publishButton = screen.getByRole('button', { name: /发\s*布/ });
    await waitFor(() => expect(publishButton).toBeEnabled());
    await userEvent.click(publishButton);

    await waitFor(() => {
      expect(screen.getByTestId('error-alert')).toBeInTheDocument();
    });
    expect(screen.getByText('RELEASE_VERSION_NOT_FOUND')).toBeInTheDocument();
  });

  it('查询灰度路由展示命中版本与分桶', async () => {
    mockedRouting.mockResolvedValue({
      artifactId: 'customer-order',
      environment: 'STAGING',
      canaryVersion: 'V2',
      stableVersion: 'V1',
      canaryPercent: 50,
      bucket: 12,
      routedVersion: 'V2',
      route: 'CANARY',
    });
    render(<ReleasePage />);
    await userEvent.click(await screen.findByRole('button', { name: /查询路由/ }));
    await waitFor(() => expect(screen.getByText(/12 \/ 灰度 50%/)).toBeInTheDocument());
    expect(screen.getAllByText('V2').length).toBeGreaterThan(0);
    expect(mockedRouting).toHaveBeenCalledWith({
      artifactId: 'customer-order',
      environment: 'STAGING',
      subjectKey: 'user-1',
    });
  });
});
