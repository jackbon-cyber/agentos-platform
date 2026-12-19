// d:\myproject\agentos-platform\agentos-studio-web\src\components\ObjectTable.tsx
import { Table } from 'antd';
import type { ContextObject } from '../api/types';

const columns = [
  { title: '对象 ID', dataIndex: 'id', key: 'id' },
  { title: '类型', dataIndex: 'type', key: 'type' },
  {
    title: '属性',
    dataIndex: 'properties',
    key: 'properties',
    render: (properties: Record<string, unknown>) => (
      <code>{JSON.stringify(properties)}</code>
    ),
  },
];

/**
 * 语义子图对象表。
 *
 * 为什么用表格而不是图：阶段 0 的目标是让调用方核对「拿到的是哪些对象」，
 * 表格信息密度更高；关系图属于后续变更。
 */
export function ObjectTable({ objects }: { objects: ContextObject[] }) {
  return (
    <Table
      data-testid="object-table"
      rowKey="id"
      size="small"
      pagination={false}
      columns={columns}
      dataSource={objects}
    />
  );
}
