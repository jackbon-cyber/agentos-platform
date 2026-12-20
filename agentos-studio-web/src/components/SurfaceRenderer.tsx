// d:\myproject\agentos-platform\agentos-studio-web\src\components\SurfaceRenderer.tsx
import { Alert, Descriptions, List, Table, Tag, Typography } from 'antd';

/**
 * UI 表面的组件类型白名单。
 *
 * 与后端 `UiComponentType` 保持一致：后端是唯一可信的校验点，
 * 这里只做防御性检查，避免未知内容被渲染出来。
 */
export type SurfaceComponentType = 'TEXT' | 'TABLE' | 'CHOICE' | 'STATUS';

export interface SurfaceComponent {
  id: string;
  type: SurfaceComponentType;
  props: Record<string, string>;
}

export interface Surface {
  id: string;
  title: string;
  components: SurfaceComponent[];
}

const KNOWN_TYPES: ReadonlySet<string> = new Set<SurfaceComponentType>([
  'TEXT',
  'TABLE',
  'CHOICE',
  'STATUS',
]);

const STATUS_COLORS: Record<string, string> = {
  SUCCEEDED: 'green',
  EXECUTED: 'green',
  PENDING: 'gold',
  REJECTED: 'red',
  FAILED: 'red',
};

/**
 * 按类型渲染单个组件。
 *
 * 为什么未知类型渲染为提示而不是「尽力渲染」：
 * 尽力渲染会让未知内容以不可预期的方式出现在界面上。
 * 为什么文本一律作为子节点：绝不使用 dangerouslySetInnerHTML，
 * 智能体输出属于不可信输入。
 */
function renderComponent(component: SurfaceComponent) {
  if (!KNOWN_TYPES.has(component.type)) {
    return (
      <Alert
        key={component.id}
        type="warning"
        showIcon
        message={`不支持的组件类型：${component.type}`}
      />
    );
  }

  switch (component.type) {
    case 'TEXT':
      return <Typography.Paragraph key={component.id}>{component.props.text}</Typography.Paragraph>;
    case 'TABLE': {
      const columns = (component.props.columns ?? '')
        .split(',')
        .map((name) => name.trim())
        .filter(Boolean);
      const rows = (component.props.rows ?? '')
        .split(';')
        .filter((row) => row.trim().length > 0)
        .map((row, rowIndex) => {
          const cells = row.split(',');
          const record: Record<string, string> = { key: String(rowIndex) };
          columns.forEach((column, columnIndex) => {
            record[column] = (cells[columnIndex] ?? '').trim();
          });
          return record;
        });
      return (
        <Table
          key={component.id}
          size="small"
          pagination={false}
          columns={columns.map((column) => ({ title: column, dataIndex: column, key: column }))}
          dataSource={rows}
        />
      );
    }
    case 'CHOICE': {
      const options = (component.props.options ?? '')
        .split(',')
        .map((option) => option.trim())
        .filter(Boolean);
      return (
        <List
          key={component.id}
          size="small"
          header={<Typography.Text strong>选项</Typography.Text>}
          dataSource={options}
          renderItem={(option) => <List.Item>{option}</List.Item>}
        />
      );
    }
    case 'STATUS': {
      const status = component.props.status ?? '';
      return (
        <Descriptions key={component.id} size="small" column={1}>
          <Descriptions.Item label="状态">
            <Tag color={STATUS_COLORS[status] ?? 'default'}>{status}</Tag>
          </Descriptions.Item>
          {component.props.detail ? (
            <Descriptions.Item label="详情">{component.props.detail}</Descriptions.Item>
          ) : null}
        </Descriptions>
      );
    }
    default:
      return null;
  }
}

/**
 * 渲染一个 UI 表面。
 *
 * 为什么按类型分派而不是通用拼接：每种组件的字段含义不同，
 * 通用拼接只能输出键值对，无法表达表格的行列关系。
 */
export function SurfaceRenderer({ surface }: { surface: Surface }) {
  return (
    <div data-testid="surface-renderer">
      <Typography.Title level={5}>{surface.title}</Typography.Title>
      {surface.components.map(renderComponent)}
    </div>
  );
}
