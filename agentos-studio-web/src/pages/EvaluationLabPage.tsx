// d:\myproject\agentos-platform\agentos-studio-web\src\pages\EvaluationLabPage.tsx
import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Input, Space, Table, Tag, Typography } from 'antd';
import { getEvaluationDashboard, listEvalRuns, runEvaluation } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type { EvalRunRecord, EvalSampleResult, EvaluationDashboard } from '../api/types';

const { Text } = Typography;

/**
 * Evaluation Lab：经真实桥接链产出后按期望关键词判定。
 *
 * 为什么展示存储模式：进程内存储重启会丢失记录，界面如实标注而非假装持久化。
 */
export function EvaluationLabPage() {
  const [workspaceId, setWorkspaceId] = useState('ws-a');
  const [task, setTask] = useState('查询高风险客户订单');
  const [expectedKeyword, setExpectedKeyword] = useState('');
  const [current, setCurrent] = useState<EvalRunRecord | undefined>(undefined);
  const [history, setHistory] = useState<EvalRunRecord[]>([]);
  const [dashboard, setDashboard] = useState<EvaluationDashboard | undefined>(undefined);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  const refreshHistory = useCallback(async () => {
    try {
      setHistory(await listEvalRuns());
    } catch {
      // 历史加载失败不阻塞本次运行；错误在运行提交时统一提示。
    }
    try {
      setDashboard(await getEvaluationDashboard());
    } catch {
      // 看板加载失败不阻塞评估运行；后端聚合，失败时仅不展示汇总。
    }
  }, []);

  useEffect(() => {
    void refreshHistory();
  }, [refreshHistory]);

  async function onRun() {
    setLoading(true);
    setError(null);
    try {
      const record = await runEvaluation([
        {
          sampleId: 'browser-sample-1',
          workspaceId,
          task,
          expectedKeyword: expectedKeyword || undefined,
          parameters: {},
        },
      ]);
      setCurrent(record);
      await refreshHistory();
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    } finally {
      setLoading(false);
    }
  }

  return (
    <Space direction="vertical" style={{ width: '100%' }}>
      {dashboard ? (
        <Card title="统一评估看板（本租户）" data-testid="eval-dashboard">
          <Space wrap>
            <Text>评估运行：{dashboard.evalRunCount}</Text>
            <Text>
              通过率：{(dashboard.passRate * 100).toFixed(1)}%（{dashboard.passedSamples}/
              {dashboard.totalSamples}）
            </Text>
            <Text>
              遥测：
              {Object.entries(dashboard.telemetryByType)
                .map(([type, count]) => `${type}=${count}`)
                .join('，') || '无'}
            </Text>
            <Text>
              当前发布：
              {dashboard.currentVersion
                ? `${dashboard.currentVersion}，灰度 ${dashboard.currentCanaryPercent}%`
                : '未指定制品'}
            </Text>
          </Space>
        </Card>
      ) : null}
      <Card title="Evaluation Lab">
        <Space wrap>
          <Input
            aria-label="Workspace"
            addonBefore="Workspace"
            value={workspaceId}
            onChange={(event) => setWorkspaceId(event.target.value)}
            style={{ width: 220 }}
          />
          <Input
            aria-label="评估任务"
            addonBefore="任务"
            value={task}
            onChange={(event) => setTask(event.target.value)}
            style={{ width: 360 }}
          />
          <Input
            aria-label="期望关键词"
            addonBefore="期望关键词"
            value={expectedKeyword}
            onChange={(event) => setExpectedKeyword(event.target.value)}
            placeholder="可选，留空表示产出非空即通过"
            style={{ width: 280 }}
          />
          <Button type="primary" loading={loading} onClick={() => void onRun()}>
            运行评估
          </Button>
        </Space>

        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

        {current ? (
          <div data-testid="eval-current-run" style={{ marginTop: 16 }}>
            <Space>
              <Text>
                运行 {current.runId}：通过 {current.passed}/{current.total}
              </Text>
              <Tag>存储：{current.storageMode}</Tag>
            </Space>
            <Table<EvalSampleResult>
              size="small"
              rowKey={(row) => row.sampleId}
              dataSource={current.results}
              pagination={false}
              columns={[
                { title: '样本', dataIndex: 'sampleId' },
                {
                  title: '结果',
                  dataIndex: 'passed',
                  render: (value: boolean) => (
                    <Tag color={value ? 'green' : 'red'}>{value ? '通过' : '失败'}</Tag>
                  ),
                },
                { title: '实际摘要', dataIndex: 'actualSummary' },
                {
                  title: '错误',
                  dataIndex: 'errorCode',
                  render: (value: string | null, row: EvalSampleResult) =>
                    value ? `${value} ${row.errorMessage ?? ''}` : '-',
                },
              ]}
            />
          </div>
        ) : (
          <Text type="secondary">尚未运行评估。</Text>
        )}
      </Card>

      <Card title="运行历史（本租户）">
        <Table<EvalRunRecord>
          size="small"
          rowKey={(row) => row.runId}
          dataSource={history}
          pagination={false}
          columns={[
            { title: '运行标识', dataIndex: 'runId' },
            { title: '时间', dataIndex: 'createdAt' },
            {
              title: '通过',
              render: (_: unknown, row: EvalRunRecord) => `${row.passed}/${row.total}`,
            },
            { title: '存储模式', dataIndex: 'storageMode' },
          ]}
        />
      </Card>
    </Space>
  );
}
