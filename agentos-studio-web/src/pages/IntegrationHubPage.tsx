// d:\myproject\agentos-platform\agentos-studio-web\src\pages\IntegrationHubPage.tsx
import { useCallback, useEffect, useState } from 'react';
import { Button, Card, Input, Space, Table, Tag, Typography } from 'antd';
import {
  deleteConnector,
  listConnectors,
  probeConnector,
  registerConnector,
} from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type { Connector, ProbeResult } from '../api/types';

const { Text } = Typography;

/**
 * Integration Hub：连接器登记与真实连通性探测。
 *
 * 为什么只存 credentialRef：明文密钥禁止入库，后端会拒绝疑似明文的引用。
 */
export function IntegrationHubPage() {
  const [connectorId, setConnectorId] = useState('customer-rest');
  const [kind, setKind] = useState('REST');
  const [baseUri, setBaseUri] = useState('http://localhost:8082/api/agentos/health');
  const [credentialRef, setCredentialRef] = useState('vault-ref/customer-order');
  const [connectors, setConnectors] = useState<Connector[]>([]);
  const [probes, setProbes] = useState<Record<string, ProbeResult>>({});
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);
  const [registering, setRegistering] = useState(false);

  const refresh = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setConnectors(await listConnectors());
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

  async function register() {
    setRegistering(true);
    setError(null);
    try {
      await registerConnector({ connectorId, kind, baseUri, credentialRef });
      await refresh();
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    } finally {
      setRegistering(false);
    }
  }

  async function probe(id: string) {
    setError(null);
    try {
      const result = await probeConnector(id);
      setProbes((previous) => ({ ...previous, [id]: result }));
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    }
  }

  async function remove(id: string) {
    setError(null);
    try {
      await deleteConnector(id);
      await refresh();
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    }
  }

  return (
    <Space direction="vertical" style={{ width: '100%' }}>
      <Card title="登记连接器">
        <Space wrap>
          <Input
            aria-label="连接器标识"
            addonBefore="标识"
            value={connectorId}
            onChange={(event) => setConnectorId(event.target.value)}
            style={{ width: 220 }}
          />
          <Input
            aria-label="类型"
            addonBefore="类型"
            value={kind}
            onChange={(event) => setKind(event.target.value)}
            style={{ width: 160 }}
          />
          <Input
            aria-label="基地址"
            addonBefore="基地址"
            value={baseUri}
            onChange={(event) => setBaseUri(event.target.value)}
            style={{ width: 380 }}
          />
          <Input
            aria-label="凭据引用"
            addonBefore="凭据引用"
            value={credentialRef}
            onChange={(event) => setCredentialRef(event.target.value)}
            style={{ width: 280 }}
          />
          <Button type="primary" loading={registering} onClick={() => void register()}>
            登记
          </Button>
        </Space>
        <Text type="secondary">只存引用名（如 vault-ref/...），禁止填写明文密钥。</Text>
        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}
      </Card>

      <Card title="已登记连接器（本租户）">
        <Table<Connector>
          size="small"
          rowKey={(row) => row.connectorId}
          dataSource={connectors}
          pagination={false}
          columns={[
            { title: '标识', dataIndex: 'connectorId' },
            { title: '类型', dataIndex: 'kind' },
            { title: '基地址', dataIndex: 'baseUri' },
            { title: '凭据引用', dataIndex: 'credentialRef' },
            {
              title: '连通性',
              render: (_: unknown, row: Connector) => {
                const result = probes[row.connectorId];
                if (!result) {
                  return '-';
                }
                return result.reachable ? (
                  <Tag color="green">可达 {result.statusCode}</Tag>
                ) : (
                  <Tag color="red">不可达：{result.error}</Tag>
                );
              },
            },
            {
              title: '操作',
              render: (_: unknown, row: Connector) => (
                <Space>
                  <Button size="small" onClick={() => void probe(row.connectorId)}>
                    测试连通性
                  </Button>
                  <Button size="small" danger onClick={() => void remove(row.connectorId)}>
                    注销
                  </Button>
                </Space>
              ),
            },
          ]}
        />
      </Card>
    </Space>
  );
}
