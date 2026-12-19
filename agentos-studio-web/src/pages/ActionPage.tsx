// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ActionPage.tsx
import { useState } from 'react';
import { Button, Card, Input, Space, Tag } from 'antd';
import { executeAction } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type { ActionResponse } from '../api/types';

/** 生成简单的幂等键：同一表单重复点击应由后端拒绝，而不是前端静默复用。 */
function newKey(): string {
  return crypto.randomUUID();
}

/**
 * Action 页：提交动作 → 展示执行结果或可定位的失败原因。
 *
 * 为什么失败时不显示成功标记：混淆成功与失败会让操作者误以为业务已生效。
 */
export function ActionPage() {
  const [tenantId, setTenantId] = useState('t-1');
  const [actionId, setActionId] = useState('ChangeLevel');
  const [idempotencyKey, setIdempotencyKey] = useState(newKey());
  const [result, setResult] = useState<ActionResponse | null>(null);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  async function onSubmit() {
    setLoading(true);
    setError(null);
    setResult(null);
    try {
      const response = await executeAction({
        tenantId,
        actionId,
        idempotencyKey,
        parameters: { customerId: 'C001', level: 'VIP' },
      });
      setResult(response);
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({
        code: known.code ?? 'UNKNOWN',
        message: known.message ?? '请求失败',
      });
    } finally {
      setLoading(false);
    }
  }

  return (
    <Card title="Action 执行">
      <Space direction="vertical" style={{ width: '100%' }}>
        <Input
          aria-label="租户"
          value={tenantId}
          onChange={(event) => setTenantId(event.target.value)}
        />
        <Input
          aria-label="动作"
          value={actionId}
          onChange={(event) => setActionId(event.target.value)}
        />
        <Input
          aria-label="幂等键"
          value={idempotencyKey}
          onChange={(event) => setIdempotencyKey(event.target.value)}
        />
        <Space>
          <Button type="primary" loading={loading} onClick={onSubmit}>
            执行
          </Button>
          <Button onClick={() => setIdempotencyKey(newKey())}>换一个幂等键</Button>
        </Space>

        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

        {result ? (
          <div data-testid="action-success">
            <Tag color="green">{result.status}</Tag>
            <code>{JSON.stringify(result.result)}</code>
          </div>
        ) : null}
      </Space>
    </Card>
  );
}
