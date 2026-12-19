// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ContextPage.tsx
import { useState } from 'react';
import { Button, Card, Descriptions, Input, Space, Tag } from 'antd';
import { buildContext } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import { EvidenceList } from '../components/EvidenceList';
import { ObjectTable } from '../components/ObjectTable';
import type { ContextResponse } from '../api/types';

/**
 * 语义上下文页：提交任务 → 展示对象、规则、证据、阶段。
 */
export function ContextPage() {
  const [tenantId, setTenantId] = useState('t-1');
  const [workspaceId, setWorkspaceId] = useState('ws-a');
  const [task, setTask] = useState('查询高风险客户订单');
  const [result, setResult] = useState<ContextResponse | null>(null);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  async function onSubmit() {
    setLoading(true);
    setError(null);
    setResult(null);
    try {
      const response = await buildContext({ tenantId, workspaceId, task });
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
    <Card title="语义上下文">
      <Space direction="vertical" style={{ width: '100%' }}>
        <Input
          aria-label="租户"
          value={tenantId}
          onChange={(event) => setTenantId(event.target.value)}
        />
        <Input
          aria-label="Workspace"
          value={workspaceId}
          onChange={(event) => setWorkspaceId(event.target.value)}
        />
        <Input
          aria-label="任务"
          value={task}
          onChange={(event) => setTask(event.target.value)}
        />
        <Button type="primary" loading={loading} onClick={onSubmit}>
          构建上下文
        </Button>

        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

        {result ? (
          <>
            <Descriptions size="small" column={1} bordered>
              <Descriptions.Item label="Workspace">{result.workspaceId}</Descriptions.Item>
              <Descriptions.Item label="模型版本">{result.modelVersion}</Descriptions.Item>
              <Descriptions.Item label="生成时间">{result.generatedAt}</Descriptions.Item>
              <Descriptions.Item label="阶段">
                {result.stages.map((stage) => (
                  <Tag key={stage}>{stage}</Tag>
                ))}
              </Descriptions.Item>
              <Descriptions.Item label="规则">
                {result.rules.map((rule) => (
                  <Tag color="orange" key={rule}>
                    {rule}
                  </Tag>
                ))}
              </Descriptions.Item>
            </Descriptions>

            <Card size="small" title="对象">
              <ObjectTable objects={result.objects} />
            </Card>
            <Card size="small" title="证据链">
              <EvidenceList evidence={result.evidence} />
            </Card>
          </>
        ) : null}
      </Space>
    </Card>
  );
}
