// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ActionPage.tsx
import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Input, Space, Table, Tag } from 'antd';
import {
  executeAction,
  listPostconditionRules,
  savePostconditionRule,
} from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type { ActionResponse, PostconditionRule } from '../api/types';

/** 生成简单的幂等键：同一表单重复点击应由后端拒绝，而不是前端静默复用。 */
function newKey(): string {
  return crypto.randomUUID();
}

/**
 * 判定结论的展示颜色。
 *
 * 为什么 `NOT_CONFIGURED` 不是绿色：动作本身成功了，
 * 但结果没有被验证；用成功色会让人把它读成「校验通过」。
 */
const VERDICT_COLORS: Record<string, string> = {
  VERIFIED: 'green',
  NOT_CONFIGURED: 'gold',
  MISMATCH: 'red',
  ABSENT: 'red',
};

/**
 * Action 页：配置回查规则 → 提交动作 → 展示执行结果或可定位的失败原因。
 *
 * 为什么失败时不显示成功标记：混淆成功与失败会让操作者误以为业务已生效。
 * 为什么把判定结论单独展示：下游返回成功不等于业务状态真的变了。
 */
export function ActionPage() {
  const [tenantId, setTenantId] = useState('t-1');
  const [actionId, setActionId] = useState('ChangeLevel');
  const [idempotencyKey, setIdempotencyKey] = useState(newKey());
  const [result, setResult] = useState<ActionResponse | null>(null);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  const [rules, setRules] = useState<PostconditionRule[]>([]);
  const [stateKey, setStateKey] = useState('customer:C001:level');
  const [expectedValue, setExpectedValue] = useState('VIP');
  const [compensationAction, setCompensationAction] = useState('RevertLevel');

  const refreshRules = useCallback(async () => {
    try {
      setRules(await listPostconditionRules());
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '规则加载失败' });
    }
  }, []);

  useEffect(() => {
    void refreshRules();
  }, [refreshRules]);

  async function onSaveRule() {
    setError(null);
    try {
      await savePostconditionRule(actionId, {
        stateKey,
        expectedValue,
        requirePresent: true,
        compensationAction: compensationAction || null,
      });
      await refreshRules();
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '规则保存失败' });
    }
  }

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

  const verdict = result?.result?.postcondition_verdict as string | undefined;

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

        <Card size="small" title="回查规则">
          <Space wrap>
            <Input
              aria-label="状态键"
              addonBefore="状态键"
              value={stateKey}
              onChange={(event) => setStateKey(event.target.value)}
              style={{ width: 300 }}
            />
            <Input
              aria-label="期望值"
              addonBefore="期望值"
              value={expectedValue}
              onChange={(event) => setExpectedValue(event.target.value)}
              style={{ width: 220 }}
            />
            <Input
              aria-label="补偿动作"
              addonBefore="补偿"
              value={compensationAction}
              onChange={(event) => setCompensationAction(event.target.value)}
              style={{ width: 220 }}
            />
            <Button onClick={() => void onSaveRule()}>保存规则</Button>
          </Space>
          <Table<PostconditionRule>
            size="small"
            style={{ marginTop: 12 }}
            rowKey="actionId"
            dataSource={rules}
            pagination={false}
            columns={[
              { title: '动作', dataIndex: 'actionId' },
              { title: '状态键', dataIndex: 'stateKey' },
              { title: '期望值', dataIndex: 'expectedValue' },
              { title: '补偿动作', dataIndex: 'compensationAction' },
            ]}
          />
        </Card>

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
            {verdict ? (
              <Tag data-testid="postcondition-verdict" color={VERDICT_COLORS[verdict] ?? 'default'}>
                {verdict}
              </Tag>
            ) : null}
            <code>{JSON.stringify(result.result)}</code>
          </div>
        ) : null}
      </Space>
    </Card>
  );
}
