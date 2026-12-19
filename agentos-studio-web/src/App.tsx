// d:\myproject\agentos-platform\agentos-studio-web\src\App.tsx
import { Layout, Menu } from 'antd';
import { useState } from 'react';
import { ActionPage } from './pages/ActionPage';
import { ContextPage } from './pages/ContextPage';
import { McpPage } from './pages/McpPage';

const { Sider, Content, Header } = Layout;

const PAGES = [
  { key: 'context', label: '语义上下文', render: () => <ContextPage /> },
  { key: 'mcp', label: 'MCP 工具', render: () => <McpPage /> },
  { key: 'action', label: 'Action 执行', render: () => <ActionPage /> },
];

/**
 * 控制台外壳。
 *
 * 为什么用 Menu 而不是路由：阶段 0 只有三个面板且无需深链接，
 * 引入路由会增加与后端路径重复的维护成本。
 */
export function App() {
  const [active, setActive] = useState('context');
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
