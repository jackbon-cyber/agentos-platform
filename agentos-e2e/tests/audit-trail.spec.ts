// d:\myproject\agentos-platform\agentos-e2e\tests\audit-trail.spec.ts
import { expect, test } from '@playwright/test';
import { login } from './helpers';

/** 审计检索端点，与 AuditController 保持一致。 */
const AUDIT_ENDPOINT = 'http://localhost:8082/api/agentos/audit/events';

/** 会话请求头，与前端 client.ts / 后端 SessionTenantFilter 保持一致。 */
const SESSION_HEADER = 'X-AgentOS-Session';

/**
 * 前后端联调：审计轨迹。
 *
 * 为什么走真实 HTTP 而不是页面：审计目前只有 REST 检索端点，
 * 没有对应界面；这里验证的是真实后端进程上的鉴权与只读语义。
 */
test('未认证访问审计端点被拒绝', async ({ request }) => {
  const response = await request.get(AUDIT_ENDPOINT);
  expect(response.status()).toBe(401);
});

test('已认证可读取审计事件且端点只读', async ({ page, request }) => {
  await login(page);

  // 从浏览器会话存储取出真实令牌，避免测试自己伪造会话。
  const token = await page.evaluate(() => window.localStorage.getItem('agentos.session'));
  expect(token).toBeTruthy();

  const authorized = await request.get(AUDIT_ENDPOINT, {
    headers: { [SESSION_HEADER]: token as string },
  });
  expect(authorized.status()).toBe(200);
  expect(Array.isArray(await authorized.json())).toBe(true);

  // 审计是只追加日志：写方法必须不被接受。
  const writeAttempt = await request.post(AUDIT_ENDPOINT, {
    headers: { [SESSION_HEADER]: token as string },
    data: { action: 'TOOL_INVOKED' },
  });
  expect([404, 405]).toContain(writeAttempt.status());
});
