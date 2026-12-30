// d:\myproject\agentos-platform\agentos-studio-web\src\pages\ReleasePage.tsx
import { useCallback, useEffect, useState } from 'react';
import {
  Button,
  Card,
  Descriptions,
  Empty,
  Input,
  InputNumber,
  Select,
  Space,
  Table,
  Tag,
} from 'antd';
import {
  currentRelease,
  getCanaryRouting,
  listArtifactVersions,
  registerArtifactVersion,
  releaseArtifact,
  releaseHistory,
  rollbackRelease,
} from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';
import type {
  ArtifactKind,
  ArtifactVersion,
  CanaryRouting,
  ReleaseEnvironment,
  ReleaseRecord,
} from '../api/types';

const ENVIRONMENTS: ReleaseEnvironment[] = ['DEV', 'STAGING', 'PRODUCTION'];
const ARTIFACT_KINDS: ArtifactKind[] = ['ONTOLOGY', 'AGENT', 'ACTION', 'POLICY'];

/**
 * Release Center 页面：登记版本 → 发布 → 查看生效版本 → 回滚。
 *
 * 为什么回滚按钮在只有一个历史版本时禁用：
 * 回滚的目标是「上一个版本」，没有历史时点击必然失败，
 * 与其让用户看到 409，不如在界面上就说明原因。
 *
 * 为什么允许传默认制品与类型：同一个页面要服务于 Release Center 与 Ontology Studio，
 * 两处的差别只是默认聚焦的制品类型，复制一份页面才是真正的重复。
 */
export function ReleasePage({
  defaultArtifactId = 'customer-order',
  defaultKind = 'ONTOLOGY',
}: {
  defaultArtifactId?: string;
  defaultKind?: ArtifactKind;
} = {}) {
  const [artifactId, setArtifactId] = useState(defaultArtifactId);
  const [environment, setEnvironment] = useState<ReleaseEnvironment>('STAGING');
  const [versions, setVersions] = useState<ArtifactVersion[]>([]);
  const [current, setCurrent] = useState<ReleaseRecord | undefined>(undefined);
  const [history, setHistory] = useState<ReleaseRecord[]>([]);
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);

  const [newVersion, setNewVersion] = useState('V1');
  const [newKind, setNewKind] = useState<ArtifactKind>(defaultKind);
  const [contentRef, setContentRef] = useState('models/customer-order/V1.json');
  const [releaseVersion, setReleaseVersion] = useState<string | undefined>(undefined);
  const [canaryPercent, setCanaryPercent] = useState(100);
  const [routingSubject, setRoutingSubject] = useState('user-1');
  const [routing, setRouting] = useState<CanaryRouting | undefined>(undefined);

  const refresh = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [nextVersions, nextCurrent, nextHistory] = await Promise.all([
        listArtifactVersions(artifactId),
        currentRelease(artifactId, environment),
        releaseHistory(artifactId, environment),
      ]);
      setVersions(nextVersions);
      setCurrent(nextCurrent);
      setHistory([...nextHistory].reverse());
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
    } finally {
      setLoading(false);
    }
  }, [artifactId, environment]);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  async function queryRouting() {
    setError(null);
    try {
      setRouting(await getCanaryRouting({ artifactId, environment, subjectKey: routingSubject }));
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
      setRouting(undefined);
    }
  }

  async function run(action: () => Promise<unknown>) {
    setLoading(true);
    setError(null);
    try {
      await action();
      await refresh();
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '请求失败' });
      setLoading(false);
    }
  }

  return (
    <Space direction="vertical" style={{ width: '100%' }}>
      <Card title="Release Center">
        <Space wrap>
          <Input
            aria-label="制品"
            addonBefore="制品"
            value={artifactId}
            onChange={(event) => setArtifactId(event.target.value)}
            style={{ width: 320 }}
          />
          <Select<ReleaseEnvironment>
            aria-label="环境"
            value={environment}
            onChange={setEnvironment}
            options={ENVIRONMENTS.map((env) => ({ value: env, label: env }))}
            style={{ width: 160 }}
          />
          <Button onClick={() => void refresh()} loading={loading}>
            刷新
          </Button>
        </Space>

        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}

        <Descriptions column={1} style={{ marginTop: 16 }} bordered size="small">
          <Descriptions.Item label="当前生效版本">
            {current ? (
              <Space>
                <Tag color="green">{current.version}</Tag>
                <span>灰度 {current.canaryPercent}%</span>
                <span>操作者 {current.operator}</span>
                {current.rollback ? <Tag color="orange">回滚记录</Tag> : null}
              </Space>
            ) : (
              <span data-testid="no-current-release">该环境尚未发布</span>
            )}
          </Descriptions.Item>
        </Descriptions>
      </Card>

      <Card title="登记版本">
        <Space wrap>
          <Input
            aria-label="版本号"
            addonBefore="版本"
            value={newVersion}
            onChange={(event) => setNewVersion(event.target.value)}
            style={{ width: 240 }}
          />
          <Select<ArtifactKind>
            aria-label="类型"
            value={newKind}
            onChange={setNewKind}
            options={ARTIFACT_KINDS.map((kind) => ({ value: kind, label: kind }))}
            style={{ width: 160 }}
          />
          <Input
            aria-label="内容引用"
            addonBefore="内容"
            value={contentRef}
            onChange={(event) => setContentRef(event.target.value)}
            style={{ width: 360 }}
          />
          <Button
            type="primary"
            onClick={() =>
              void run(() =>
                registerArtifactVersion({
                  artifactId,
                  artifactKind: newKind,
                  version: newVersion,
                  contentRef,
                  description: `${newVersion} 由工作台登记`,
                }),
              )
            }
          >
            登记
          </Button>
        </Space>
      </Card>

      <Card title="发布">
        <Space wrap>
          <Select<string>
            aria-label="发布版本"
            data-testid="release-version-select"
            placeholder="选择版本"
            value={releaseVersion}
            onChange={setReleaseVersion}
            options={versions.map((version) => ({
              value: version.version,
              label: `${version.version}（${version.artifactKind}）`,
            }))}
            style={{ width: 240 }}
          />
          <InputNumber
            aria-label="灰度比例"
            min={0}
            max={100}
            value={canaryPercent}
            onChange={(value) => setCanaryPercent(value ?? 100)}
            addonAfter="%"
            style={{ width: 160 }}
          />
          <Button
            type="primary"
            disabled={!releaseVersion}
            onClick={() =>
              void run(() =>
                releaseArtifact({
                  artifactId,
                  version: releaseVersion as string,
                  environment,
                  canaryPercent,
                }),
              )
            }
          >
            发布
          </Button>
          <Button
            danger
            disabled={history.length < 2}
            title={history.length < 2 ? '没有可回滚的历史版本' : undefined}
            onClick={() => void run(() => rollbackRelease(artifactId, environment))}
          >
            回滚
          </Button>
        </Space>
      </Card>

      <Card title="灰度路由查询">
        <Space wrap>
          <Input
            aria-label="路由主体"
            addonBefore="主体"
            value={routingSubject}
            onChange={(event) => setRoutingSubject(event.target.value)}
            style={{ width: 280 }}
          />
          <Button onClick={() => void queryRouting()}>查询路由</Button>
        </Space>
        {routing ? (
          <Descriptions column={2} style={{ marginTop: 16 }} bordered size="small">
            <Descriptions.Item label="命中版本">
              <Tag color="green">{routing.routedVersion}</Tag>
              <span>{routing.route}</span>
            </Descriptions.Item>
            <Descriptions.Item label="分桶">
              {routing.bucket} / 灰度 {routing.canaryPercent}%
            </Descriptions.Item>
            <Descriptions.Item label="灰度版本">{routing.canaryVersion}</Descriptions.Item>
            <Descriptions.Item label="稳定版本">
              {routing.stableVersion ?? '无（首次发布）'}
            </Descriptions.Item>
          </Descriptions>
        ) : (
          <div style={{ marginTop: 12 }}>尚未查询路由（只读，不改变发布记录）。</div>
        )}
      </Card>

      <Card title="已登记版本">
        <Table<ArtifactVersion>
          size="small"
          rowKey={(row) => `${row.artifactId}@${row.version}`}
          dataSource={versions}
          locale={{ emptyText: <Empty description="暂无版本" /> }}
          columns={[
            { title: '版本', dataIndex: 'version' },
            { title: '类型', dataIndex: 'artifactKind' },
            { title: '内容引用', dataIndex: 'contentRef' },
            { title: '登记时间', dataIndex: 'createdAt' },
          ]}
        />
      </Card>

      <Card title="发布历史（最新在前）">
        <Table<ReleaseRecord>
          size="small"
          rowKey={(row) => `${row.version}-${row.environment}-${row.releasedAt}-${row.rollback}`}
          dataSource={history}
          locale={{ emptyText: <Empty description="暂无发布记录" /> }}
          columns={[
            { title: '版本', dataIndex: 'version' },
            { title: '环境', dataIndex: 'environment' },
            { title: '灰度', dataIndex: 'canaryPercent', render: (value: number) => `${value}%` },
            { title: '操作者', dataIndex: 'operator' },
            {
              title: '类型',
              dataIndex: 'rollback',
              render: (value: boolean) => (value ? <Tag color="orange">回滚</Tag> : <Tag>发布</Tag>),
            },
            { title: '时间', dataIndex: 'releasedAt' },
          ]}
        />
      </Card>
    </Space>
  );
}
