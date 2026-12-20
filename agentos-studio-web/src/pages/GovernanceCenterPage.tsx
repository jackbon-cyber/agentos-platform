// d:\myproject\agentos-platform\agentos-studio-web\src\pages\GovernanceCenterPage.tsx
import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Empty, Input, Space, Table, Tag } from 'antd';
import { searchAuditEvents } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type { AuditEvent } from '../api/types';

/**
 * Governance Center：审计检索。
 *
 * 为什么不提供「清空审计」之类的入口：
 * 审计记录只追加，可修改或删除的审计在审计意义上不可信。
 */
export function GovernanceCenterPage() {
  const [target, setTarget] = useState('');
  const [events, setEvents] = useState<AuditEvent[]>([]);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  const refresh = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setEvents(await searchAuditEvents({ target: target || undefined }));
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    } finally {
      setLoading(false);
    }
  }, [target]);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  return (
    <Card title="Governance Center">
      <Space direction="vertical" style={{ width: '100%' }}>
        <Space wrap>
          <Input
            aria-label="目标过滤"
            placeholder="按目标过滤，如制品标识"
            value={target}
            onChange={(event) => setTarget(event.target.value)}
            style={{ width: 320 }}
          />
          <Button onClick={() => void refresh()} loading={loading}>
            检索
          </Button>
        </Space>

        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

        <Table<AuditEvent>
          size="small"
          rowKey={(row) => `${row.occurredAt}-${row.action}-${row.target}-${row.actor}`}
          dataSource={events}
          locale={{ emptyText: <Empty description="暂无审计事件" /> }}
          columns={[
            { title: '时间', dataIndex: 'occurredAt' },
            { title: '主体', dataIndex: 'actor' },
            {
              title: '动作',
              dataIndex: 'action',
              render: (action: string) => <Tag color="blue">{action}</Tag>,
            },
            { title: '目标', dataIndex: 'target' },
            {
              title: '结果',
              dataIndex: 'result',
              render: (result: string) => (
                <Tag color={result === 'SUCCESS' ? 'green' : 'red'}>{result}</Tag>
              ),
            },
            { title: '详情', dataIndex: 'detail' },
          ]}
        />
      </Space>
    </Card>
  );
}
