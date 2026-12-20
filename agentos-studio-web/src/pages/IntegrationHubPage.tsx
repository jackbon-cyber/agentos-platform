// d:\myproject\agentos-platform\agentos-studio-web\src\pages\IntegrationHubPage.tsx
import { Alert, Card, Space, Typography } from 'antd';

const { Paragraph } = Typography;

/**
 * Integration Hub：连接器注册、字段映射、身份画像。
 *
 * 为什么这里只有说明没有表格：
 * 后端目前只有连接器实现，没有任何管理端点。
 * 用示例数据填满界面会让人以为功能已存在，从而在真实接入时才发现是空的。
 */
export function IntegrationHubPage() {
  return (
    <Card title="Integration Hub">
      <Space direction="vertical" style={{ width: '100%' }}>
        <Alert
          data-testid="workspace-unavailable"
          type="warning"
          showIcon
          message="该工作区尚未接入后端"
          description="连接器注册、字段映射与身份画像需要后端提供管理端点，当前不存在。"
        />
        <Paragraph>
          已具备的底层能力：`agent-platform` 提供 JDBC / REST / CSV 连接器实现。
          缺少的是把它们注册、配置与观测的接口，因此本页面不展示任何数据。
        </Paragraph>
        <Paragraph type="secondary">
          接入所需：连接器 CRUD、字段映射配置、连通性测试与凭据引用管理。
        </Paragraph>
      </Space>
    </Card>
  );
}
