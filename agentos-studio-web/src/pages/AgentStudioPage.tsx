// d:\myproject\agentos-platform\agentos-studio-web\src\pages\AgentStudioPage.tsx
import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Empty, Space, Table, Tag, Typography } from 'antd';
import { listAgentCards } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type { AgentCard, AgentSkill } from '../api/types';

const { Paragraph } = Typography;

/**
 * Agent Studio：智能体卡片、能力与技能。
 *
 * 为什么技能单独展开成表：卡片的技能是「以什么接口做」，
 * 调用方需要逐项核对 inputSchema，塞进一行文本里无法阅读。
 */
export function AgentStudioPage() {
  const [cards, setCards] = useState<AgentCard[]>([]);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  const refresh = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setCards(await listAgentCards());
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
        title="Agent Studio"
        extra={
          <Button onClick={() => void refresh()} loading={loading}>
            刷新
          </Button>
        }
      >
        <Paragraph type="secondary">
          智能体通过 A2A 卡片自描述能力与技能；该列表来自后端注册表。
        </Paragraph>

        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

        <Table<AgentCard>
          size="small"
          rowKey="name"
          dataSource={cards}
          locale={{ emptyText: <Empty description="暂无智能体卡片" /> }}
          expandable={{
            expandedRowRender: (card) => (
              <Table<AgentSkill>
                size="small"
                rowKey="id"
                pagination={false}
                dataSource={card.skills}
                columns={[
                  { title: '技能', dataIndex: 'id' },
                  { title: '说明', dataIndex: 'description' },
                  { title: '输入模式', dataIndex: 'inputSchema' },
                ]}
              />
            ),
          }}
          columns={[
            { title: '名称', dataIndex: 'name' },
            { title: '版本', dataIndex: 'version' },
            { title: '说明', dataIndex: 'description' },
            {
              title: '能力',
              dataIndex: 'capabilities',
              render: (capabilities: AgentCard['capabilities']) => (
                <>
                  {capabilities.map((capability) => (
                    <Tag key={capability.id}>{capability.id}</Tag>
                  ))}
                </>
              ),
            },
            {
              title: '技能数',
              dataIndex: 'skills',
              render: (skills: AgentSkill[]) => skills.length,
            },
          ]}
        />
      </Card>
    </Space>
  );
}
