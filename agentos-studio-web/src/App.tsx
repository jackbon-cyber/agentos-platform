// d:\myproject\agentos-platform\agentos-studio-web\src\App.tsx
import { Layout, Menu } from 'antd';
import { useState } from 'react';
import { getSessionToken } from './api/client';
import { ActionPage } from './pages/ActionPage';
import { ContextPage } from './pages/ContextPage';
import { LoginPage } from './pages/LoginPage';
import { McpPage } from './pages/McpPage';
import { ReleasePage } from './pages/ReleasePage';

const { Sider, Content, Header } = Layout;

/**
 * 工作台导航。
 *
 * 为什么集中成一张表：新增工作区只需加一行，
 * 不需要改动外壳的渲染逻辑，也不会漏掉菜单与内容区的任何一侧。
 */
const PAGES = [
  { key: 'context', label: '语义上下文', render: () => <ContextPage /> },
  { key: 'mcp', label: 'MCP 工具', render: () => <McpPage /> },
  { key: 'action', label: 'Action 执行', render: () => <ActionPage /> },
  { key: 'release', label: 'Release Center', render: () => <ReleasePage /> },
];

/**
 * 控制台外壳。
 *
 * 为什么未登录时只渲染登录面板：
 * 后端所有业务端点都要求会话，提前渲染其他面板只会产生一串 401。
 */
export function App() {
  const [authenticated, setAuthenticated] = useState(Boolean(getSessionToken()));
  const [active, setActive] = useState('context');

  if (!authenticated) {
    return (
      <Layout style={{ minHeight: '100vh', padding: 48 }}>
        <LoginPage onLoggedIn={() => setAuthenticated(true)} />
      </Layout>
    );
  }

  const current = PAGES.find((page) => page.key === active) ?? PAGES[0];

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider width={200}>
        <Menu
          mode="inline"
          selectedKeys={[active]}
          onClick={(event) => setActive(event.key)}
          items={PAGES.map((page) => ({ key: page.key, label: page.label }))}
        />
      </Sider>
      <Layout>
        <Header style={{ background: '#fff' }}>AgentOS Studio</Header>
        <Content style={{ padding: 16 }}>{current.render()}</Content>
      </Layout>
    </Layout>
  );
}
