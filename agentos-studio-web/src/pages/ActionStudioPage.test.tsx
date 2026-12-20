// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ActionStudioPage.test.tsx
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ActionStudioPage } from './ActionStudioPage';
import { validateUiSurface } from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return { ...actual, validateUiSurface: vi.fn() };
});

const mockedValidate = vi.mocked(validateUiSurface);

describe('ActionStudioPage', () => {
  beforeEach(() => {
    mockedValidate.mockReset();
  });

  it('合法表面显示合法判定', async () => {
    mockedValidate.mockResolvedValue({ valid: true, issues: [] });

    render(<ActionStudioPage />);
    await userEvent.click(screen.getByRole('button', { name: '校验合法表面' }));

    await waitFor(() => {
      expect(screen.getByTestId('surface-verdict')).toHaveTextContent('合法');
    });
  });

  it('非法表面列出问题', async () => {
    mockedValidate.mockResolvedValue({
      valid: false,
      issues: ['未知组件类型: CHART'],
    });

    render(<ActionStudioPage />);
    await userEvent.click(screen.getByRole('button', { name: '校验非法表面' }));

    await waitFor(() => {
      expect(screen.getByText('未知组件类型: CHART')).toBeInTheDocument();
    });
    expect(screen.getByTestId('surface-verdict')).toHaveTextContent('非法');
  });
});
