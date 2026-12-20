// d:\myproject\agentos-platform\agentos-studio-web\src\workbench\Workbench.tsx
import { useState } from 'react';
import { Layout, Menu, Tag, Typography } from 'antd';
import { WORKSPACES, findWorkspace } from './workspace-registry';
import { WorkbenchHeader } from './WorkbenchHeader';

const { Sider, Content, Header } = Layout;
const { Paragraph, Title } = Typography;

/**
 * 统一 FDE 工作台外壳。
 *
 * 为什么导航与内容都来自同一张注册表：
 * 两处分别维护会出现「菜单里有、内容区没有」的漂移；
 * 由注册表驱动时，新增工作区只需改一处。
 */
export function Workbench({
  userId,
  workspaceId,
  onLoggedOut,
}: {
  userId: string;
  workspaceId: string;
  onLoggedOut: () => void;
}) {
  const [activeKey, setActiveKey] = useState(WORKSPACES[0].key);
  const active = findWorkspace(activeKey) ?? WORKSPACES[0];

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider width={260} theme="light">
        <Menu
          mode="inline"
          data-testid="workspace-nav"
          selectedKeys={[active.key]}
          onClick={(event) => setActiveKey(event.key)}
          items={WORKSPACES.map((workspace) => ({
            key: workspace.key,
            label: (
              <span>
                {workspace.label}
                {workspace.availability === 'UNAVAILABLE' ? (
                  <Tag style={{ marginLeft: 8 }} color="default">
                    未接入
                  </Tag>
                ) : null}
              </span>
            ),
          }))}
        />
      </Sider>
      <Layout>
        <Header style={{ background: '#fff', height: 'auto', padding: 16 }}>
          <WorkbenchHeader
            userId={userId}
            workspaceId={workspaceId}
            onLoggedOut={onLoggedOut}
          />
        </Header>
        <Content style={{ padding: 16 }}>
          <Title level={4}>{active.label}</Title>
          <Paragraph type="secondary">{active.summary}</Paragraph>
          <div data-testid={`workspace-${active.key}`}>{active.render()}</div>
        </Content>
      </Layout>
    </Layout>
  );
}
