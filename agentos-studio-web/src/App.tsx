// d:\myproject\agentos-platform\agentos-studio-web\src\App.tsx
import { Layout } from 'antd';
import { useState } from 'react';
import { getSessionToken, setSessionToken } from './api/client';
import { LoginPage } from './pages/LoginPage';
import { Workbench } from './workbench/Workbench';

/**
 * 应用入口。
 *
 * 为什么未登录时只渲染登录面板：
 * 后端所有业务端点都要求会话，提前渲染工作台只会产生一串 401。
 *
 * 为什么在这里保存身份而不是让各页面自取：
 * 页头需要用户与 Workspace，重复请求登录态只会产生不一致的副本。
 */
export function App() {
  const [identity, setIdentity] = useState<{
    userId: string;
    workspaceId: string;
  } | null>(
    // 刷新页面后会话仍在 localStorage 中，但身份没有缓存，
    // 因此只在有令牌时展示工作台，身份用占位值，避免误判为已登出。
    getSessionToken() ? { userId: '已登录用户', workspaceId: '由会话推导' } : null,
  );

  function onLoggedOut() {
    setSessionToken(undefined);
    setIdentity(null);
  }

  if (!identity) {
    return (
      <Layout style={{ minHeight: '100vh', padding: 48 }}>
        <LoginPage
          onLoggedIn={(response) =>
            setIdentity({ userId: response.userId, workspaceId: response.workspaceId })
          }
        />
      </Layout>
    );
  }

  return (
    <Workbench
      userId={identity.userId}
      workspaceId={identity.workspaceId}
      onLoggedOut={onLoggedOut}
    />
  );
}
