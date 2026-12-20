// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ActionStudioPage.tsx
import { useState } from 'react';
import { Button, Card, Space, Tag, Typography } from 'antd';
import { validateUiSurface } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import { SurfaceRenderer } from '../components/SurfaceRenderer';
import type { UiSurface } from '../api/types';
import { ActionPage } from './ActionPage';

const { Paragraph } = Typography;

/** 一份合法的示例表面：用于演示校验通过的样子。 */
const VALID_SURFACE: UiSurface = {
  id: 'demo-surface',
  title: '客户等级变更结果',
  components: [
    { id: 'c1', type: 'STATUS', props: { status: 'EXECUTED', detail: '等级已更新为 VIP' } },
    { id: 'c2', type: 'TEXT', props: { text: '变更已写入客户主数据。' } },
  ],
};

/**
 * 一份非法表面：含未知组件类型，用于演示校验拒绝。
 *
 * 为什么要强制转型：未知类型在类型层面本就不该存在，
 * 这正是我们要验证后端会拒绝的情形，因此必须绕过编译期检查。
 */
const INVALID_SURFACE = {
  id: 'invalid-surface',
  title: '非法表面',
  components: [{ id: 'c1', type: 'CHART', props: {} }],
} as unknown as UiSurface;

/**
 * Action Studio：执行 Action 并校验智能体返回的 UI 表面。
 *
 * 为什么把表面校验放在这里：Action 的返回值最终要渲染给人看，
 * 校验与执行属于同一条链路；分开会让「能执行但渲染不出来」的问题漏到线上。
 */
export function ActionStudioPage() {
  const [issues, setIssues] = useState<string[] | null>(null);
  const [valid, setValid] = useState<boolean | null>(null);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);

  async function check(surface: UiSurface) {
    setError(null);
    try {
      const result = await validateUiSurface(surface);
      setValid(result.valid);
      setIssues(result.issues);
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    }
  }

  return (
    <Space direction="vertical" style={{ width: '100%' }}>
      <ActionPage />

      <Card title="UI 表面校验">
        <Space direction="vertical" style={{ width: '100%' }}>
          <Paragraph type="secondary">
            智能体输出的界面描述在渲染前必须由后端校验；前端只做防御性检查。
          </Paragraph>
          <Space wrap>
            <Button onClick={() => void check(VALID_SURFACE)}>校验合法表面</Button>
            <Button onClick={() => void check(INVALID_SURFACE)}>校验非法表面</Button>
          </Space>

          {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

          {valid !== null ? (
            <div data-testid="surface-verdict">
              <Tag color={valid ? 'green' : 'red'}>{valid ? '合法' : '非法'}</Tag>
              {issues && issues.length > 0 ? (
                <ul>
                  {issues.map((issue) => (
                    <li key={issue}>{issue}</li>
                  ))}
                </ul>
              ) : null}
            </div>
          ) : null}

          <SurfaceRenderer surface={VALID_SURFACE} />
        </Space>
      </Card>
    </Space>
  );
}
