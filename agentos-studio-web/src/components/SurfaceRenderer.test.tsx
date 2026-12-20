// d:\myproject\agentos-platform\agentos-studio-web\src\components\SurfaceRenderer.test.tsx
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { SurfaceRenderer, type Surface } from './SurfaceRenderer';

/**
 * 渲染器测试。
 *
 * 重点不是「好看」，而是两条安全性质：
 * 未知类型不渲染内容、文本不被当作 HTML 执行。
 */
describe('SurfaceRenderer', () => {
  it('渲染文本组件为文本节点', () => {
    const surface: Surface = {
      id: 's1',
      title: '结果',
      components: [{ id: 't', type: 'TEXT', props: { text: '结论：可以执行' } }],
    };

    render(<SurfaceRenderer surface={surface} />);

    expect(screen.getByText('结论：可以执行')).toBeInTheDocument();
  });

  it('文本中的标签不会被当作 HTML 执行', () => {
    const surface: Surface = {
      id: 's1',
      title: '结果',
      components: [
        { id: 't', type: 'TEXT', props: { text: '<script>alert(1)</script>' } },
      ],
    };

    const { container } = render(<SurfaceRenderer surface={surface} />);

    // 作为纯文本出现，而非可执行的 script 元素。
    expect(screen.getByText('<script>alert(1)</script>')).toBeInTheDocument();
    expect(container.querySelector('script')).toBeNull();
  });

  it('表格组件渲染列名与单元格', () => {
    const surface: Surface = {
      id: 's1',
      title: '结果',
      components: [
        { id: 'tbl', type: 'TABLE', props: { columns: '名称,状态', rows: 'A,done' } },
      ],
    };

    render(<SurfaceRenderer surface={surface} />);

    expect(screen.getByText('名称')).toBeInTheDocument();
    expect(screen.getByText('done')).toBeInTheDocument();
  });

  it('选项组件渲染每个选项', () => {
    const surface: Surface = {
      id: 's1',
      title: '结果',
      components: [{ id: 'c', type: 'CHOICE', props: { options: '同意,拒绝' } }],
    };

    render(<SurfaceRenderer surface={surface} />);

    expect(screen.getByText('同意')).toBeInTheDocument();
    expect(screen.getByText('拒绝')).toBeInTheDocument();
  });

  it('未知类型只显示提示，不渲染属性内容', () => {
    const surface = {
      id: 's1',
      title: '结果',
      components: [
        { id: 'x', type: 'SCRIPT' as never, props: { text: '恶意内容' } },
      ],
    };

    render(<SurfaceRenderer surface={surface} />);

    expect(screen.getByText(/不支持的组件类型/)).toBeInTheDocument();
    expect(screen.queryByText('恶意内容')).toBeNull();
  });
});
