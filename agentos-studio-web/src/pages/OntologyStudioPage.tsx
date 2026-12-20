// d:\myproject\agentos-platform\agentos-studio-web\src\pages\OntologyStudioPage.tsx
import { Space } from 'antd';
import { ContextPage } from './ContextPage';
import { McpPage } from './McpPage';

/**
 * Ontology Studio：语义上下文构建与 MCP 工具调用。
 *
 * 为什么把两者放在同一工作区：它们都直接面向本体语义——
 * 一个回答「Agent 能拿到哪些对象与规则」，一个回答「能调用哪些本体工具」。
 * 拆到两个工作区会让使用者来回切换才能完成一次核对。
 */
export function OntologyStudioPage() {
  return (
    <Space direction="vertical" style={{ width: '100%' }}>
      <ContextPage />
      <McpPage />
    </Space>
  );
}
