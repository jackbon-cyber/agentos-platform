// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ObservabilityPage.tsx
import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Descriptions, Empty, Space, Table, Tag } from 'antd';
import { fetchHealth, searchAuditEvents } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type { AuditEvent, HealthStatus } from '../api/types';

/** 最近事件条数：够看出趋势，又不至于让页面变成完整审计台。 */
const RECENT_EVENT_LIMIT = 20;

/**
 * Observability：后端健康状态与最近业务事件。
 *
 * 为什么健康检查失败要显示成明确的非正常状态：
 * 「没有数据」与「服务挂了」在运维上是完全不同的结论，
 * 把失败渲染成空白会让人误判为一切正常。
 */
export function ObservabilityPage() {
  const [health, setHealth] = useState<HealthStatus | null>(null);
  const [events, setEvents] = useState<AuditEvent[]>([]);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  const refresh = useCallback(async () => {
    setLoading(true);
    setError(null);
    setHealth(null);
    try {
      setHealth(await fetchHealth());
      const recent = await searchAuditEvents();
      setEvents(recent.slice(0, RECENT_EVENT_LIMIT));
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  return (
    <Space direction="vertical" style={{ width: '100%' }}>
      <Card
        title="Observability"
        extra={
          <Button onClick={() => void refresh()} loading={loading}>
            刷新
          </Button>
        }
      >
        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

        <Descriptions column={1} bordered size="small">
          <Descriptions.Item label="后端状态">
            {health ? (
              <Tag color={health.status === 'UP' ? 'green' : 'red'} data-testid="health-status">
                {health.status}
              </Tag>
            ) : (
              <Tag color="red" data-testid="health-status">
                不可达
              </Tag>
            )}
          </Descriptions.Item>
          <Descriptions.Item label="组件">{health?.component ?? '—'}</Descriptions.Item>
        </Descriptions>
      </Card>

      <Card title="最近事件">
        <Table<AuditEvent>
          size="small"
          rowKey={(row) => `${row.occurredAt}-${row.action}-${row.target}-${row.actor}`}
          dataSource={events}
          locale={{ emptyText: <Empty description="暂无事件" /> }}
          columns={[
            { title: '时间', dataIndex: 'occurredAt' },
            {
              title: '动作',
              dataIndex: 'action',
              render: (action: string) => <Tag color="blue">{action}</Tag>,
            },
            { title: '目标', dataIndex: 'target' },
            { title: '主体', dataIndex: 'actor' },
          ]}
        />
      </Card>
    </Space>
  );
}
