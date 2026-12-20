// d:\myproject\agentos-platform\agentos-studio-web\src\pages\LoginPage.tsx
import { useState } from 'react';
import { Button, Card, Input, Space, Typography } from 'antd';
import { login } from '../api/client';
import type { LoginResponse } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';

const { Text } = Typography;

/**
 * 登录面板。
 *
 * 为什么登录是必须的一步而不是可选项：
 * 后端所有业务端点都要求会话，租户由会话推导；没有会话时前端只能看到 401。
 */
export function LoginPage({
  onLoggedIn,
}: {
  onLoggedIn: (response: LoginResponse) => void;
}) {
  const [userId, setUserId] = useState('demo-user');
  const [idpToken, setIdpToken] = useState('demo-idp-token');
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [loading, setLoading] = useState(false);
  const [workspaceId, setWorkspaceId] = useState<string | null>(null);

  async function onSubmit() {
    setLoading(true);
    setError(null);
    try {
      const response = await login(userId, idpToken);
      setWorkspaceId(response.workspaceId);
      onLoggedIn(response);
    } catch (caught) {
      const known = caught as { code?: string; message?: string };
      setError({ code: known.code ?? 'UNKNOWN', message: known.message ?? '登录失败' });
    } finally {
      setLoading(false);
    }
  }

  return (
    <Card title="登录 AgentOS">
      <Space direction="vertical" style={{ width: '100%' }}>
        <Input
          aria-label="用户"
          value={userId}
          onChange={(event) => setUserId(event.target.value)}
        />
        <Input
          aria-label="IdP 令牌"
          value={idpToken}
          onChange={(event) => setIdpToken(event.target.value)}
        />
        <Button type="primary" loading={loading} onClick={onSubmit}>
          登录
        </Button>
        {workspaceId ? <Text>已登录，Workspace: {workspaceId}</Text> : null}
        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}
      </Space>
    </Card>
  );
}
