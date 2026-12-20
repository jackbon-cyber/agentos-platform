// d:\myproject\agentos-platform\agentos-studio-web\src\workbench\WorkbenchHeader.tsx
import { useCallback, useEffect, useState } from 'react';
import { Button, Space, Tag, Typography } from 'antd';
import { fetchHealth, getSessionToken, logout } from '../api/client';

const { Text } = Typography;

/**
 * 工作台页头：当前用户、Workspace 与后端健康状态。
 *
 * 为什么健康状态要在这里：任何工作区报错时，第一个要回答的问题是
 * 「后端到底还在不在」，放在页头可以一眼看到，而不必逐个页面试。
 */
export function WorkbenchHeader({
  userId,
  workspaceId,
  onLoggedOut,
}: {
  userId: string;
  workspaceId: string;
  onLoggedOut: () => void;
}) {
  const [healthy, setHealthy] = useState<boolean | null>(null);

  const check = useCallback(async () => {
    try {
      const status = await fetchHealth();
      setHealthy(status.status === 'UP');
    } catch {
      // 健康检查失败本身就是结论：标记为不健康，而不是保持未知。
      setHealthy(false);
    }
  }, []);

  useEffect(() => {
    void check();
  }, [check]);

  async function onLogout() {
    const token = getSessionToken();
    if (token) {
      try {
        await logout(token);
      } catch {
        // 后端登出失败也要清除本地会话，否则用户会被困在不可用的界面里。
      }
    }
    onLoggedOut();
  }

  return (
    <Space style={{ width: '100%', justifyContent: 'space-between' }} wrap>
      <Space wrap>
        <Text strong>AgentOS FDE 工作台</Text>
        <Tag>用户 {userId}</Tag>
        <Tag>Workspace {workspaceId}</Tag>
        <Tag
          data-testid="backend-health"
          color={healthy === null ? 'default' : healthy ? 'green' : 'red'}
        >
          后端 {healthy === null ? '检测中' : healthy ? '正常' : '不可达'}
        </Tag>
      </Space>
      <Space>
        <Button size="small" onClick={() => void check()}>
          重新检测
        </Button>
        <Button size="small" onClick={() => void onLogout()}>
          登出
        </Button>
      </Space>
    </Space>
  );
}
