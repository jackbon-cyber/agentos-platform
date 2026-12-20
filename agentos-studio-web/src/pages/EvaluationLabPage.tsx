// d:\myproject\agentos-platform\agentos-studio-web\src\pages\EvaluationLabPage.tsx
import { Alert, Card, Space, Typography } from 'antd';

const { Paragraph } = Typography;

/**
 * Evaluation Lab：用例执行、回归分析、评测基准。
 *
 * 为什么不展示示例评测结果：没有评测端点时，任何数字都是编造的，
 * 而评测结论恰恰最需要可追溯。
 */
export function EvaluationLabPage() {
  return (
    <Card title="Evaluation Lab">
      <Space direction="vertical" style={{ width: '100%' }}>
        <Alert
          data-testid="workspace-unavailable"
          type="warning"
          showIcon
          message="该工作区尚未接入后端"
          description="评测用例执行与回归分析需要后端端点，当前不存在。"
        />
        <Paragraph>
          缺少的能力：用例集管理、批量执行、结果对比与回归判定。
        </Paragraph>
        <Paragraph type="secondary">
          在接入之前，回归保护依赖测试套件本身（后端 `mvn verify`、前端 `vitest`、联调 Playwright）。
        </Paragraph>
      </Space>
    </Card>
  );
}
