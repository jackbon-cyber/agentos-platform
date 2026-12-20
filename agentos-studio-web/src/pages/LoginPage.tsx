// d:\myproject\agentos-platform\agentos-studio-web\src\pages\LoginPage.tsx
import { useEffect, useState } from 'react';
import { Alert, Button, Card, Input, Space, Typography } from 'antd';
import { fetchHealth, login } from '../api/client';
import type { LoginResponse } from '../api/client';
import { ErrorAlert } from '../components/ErrorAlert';

const { Text } = Typography;

/**
 * 登录面板。
 *
 * 为什么登录是必须的一步而不是可选项：
 * 后端所有业务端点都要求会话，租户由会话推导；没有会话时前端只能看到 401。
 *
 * 为什么把认证模式显示出来：演示模式不校验 IdP 令牌。
 * 若界面看起来和接了 IdP 时一样，使用者会以为自己已经通过真实身份校验。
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
  const [idpMode, setIdpMode] = useState<string | null>(null);

  useEffect(() => {
    fetchHealth()
      .then((health) => setIdpMode(health.idpMode ?? null))
      // 健康检查失败不阻塞登录：它只是提示信息，不应成为登录的前提。
      .catch(() => setIdpMode(null));
  }, []);

  const demoMode = idpMode !== null && idpMode.includes('DEMO');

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
        {demoMode ? (
          <Alert
            type="warning"
            showIcon
            data-testid="demo-mode-warning"
            message="当前为演示模式：不校验 IdP 令牌"
            description="任何已登记账号都可登录。生产环境请以 AGENTOS_IDP_MODE=oidc 启动。"
          />
        ) : null}
        <Input
          aria-label="用户"
          value={userId}
          onChange={(event) => setUserId(event.target.value)}
        />
        <Input
          aria-label="IdP 令牌"
          placeholder="OIDC 模式下为 IdP 签发的 ID Token"
          value={idpToken}
          onChange={(event) => setIdpToken(event.target.value)}
        />
        <Button type="primary" loading={loading} onClick={onSubmit}>
          登录
        </Button>
        {workspaceId ? <Text>已登录，Workspace: {workspaceId}</Text> : null}
        {idpMode ? <Text type="secondary">认证模式：{idpMode}</Text> : null}
        {error ? <ErrorAlert code={error.code} message={error.message} /> : null}
      </Space>
    </Card>
  );
}
