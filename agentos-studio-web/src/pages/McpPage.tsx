// d:\myproject\agentos-platform\agentos-studio-web\src\pages\McpPage.tsx
import { useState } from 'react';
import { Button, Card, Input, Space, Typography } from 'antd';
import { callMcp } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type { McpResponse } from '../api/types';

const { Text } = Typography;

/**
 * MCP 页：选择工具 → 展示结果或错误。
 */
export function McpPage() {
  const [tenantId, setTenantId] = useState('t-1');
  const [tool, setTool] = useState('list_object_types');
  const [result, setResult] = useState<McpResponse | null>(null);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  async function onSubmit() {
    setLoading(true);
    setError(null);
    setResult(null);
    try {
      const response = await callMcp({ tenantId, tool, args: {} });
      setResult(response);
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    } finally {
      setLoading(false);
    }
  }

  return (
    <Card title="MCP 工具">
      <Space direction="vertical" style={{ width: '100%' }}>
        <Input
          aria-label="租户"
          value={tenantId}
          onChange={(event) => setTenantId(event.target.value)}
        />
        <Input
          aria-label="工具"
          value={tool}
          onChange={(event) => setTool(event.target.value)}
        />
        <Button type="primary" loading={loading} onClick={onSubmit}>
          调用
        </Button>

        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

        {result ? (
          <Text code data-testid="mcp-result">
            {JSON.stringify(result.data)}
          </Text>
        ) : null}
      </Space>
    </Card>
  );
}
