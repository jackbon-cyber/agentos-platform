// d:\myproject\agentos-platform\agentos-e2e\tests\action-postcondition.spec.ts
import { execFileSync } from 'node:child_process';
import { expect, test } from '@playwright/test';
import { login } from './helpers';

const BASE = 'http://localhost:8082/api/agentos';
const SESSION_HEADER = 'X-AgentOS-Session';

/** 演示账号所属租户，与 SecurityConfiguration 的 DEMO_TENANT 一致。 */
const DEMO_TENANT = 'tenant-a';

/** 联调数据库容器与库名，与 agentos-app 的默认连接一致。 */
const DB_CONTAINER = process.env.AGENTOS_DB_CONTAINER ?? 'ontology-pg';
const DB_NAME = process.env.AGENTOS_DB_NAME ?? 'agentos';
const DB_USER = process.env.AGENTOS_DB_SUPERUSER ?? 'postgres';

/**
 * 写入业务状态。
 *
 * 为什么直接写库：`business_state` 代表「外部业务系统的真实状态」，
 * 平台没有任何端点是用来写它的（那本来就该由业务系统写入）。
 * 如果让平台自己写、自己读，后置校验就成了自证，等于没验证。
 */
function seedState(stateKey: string, value: string): void {
  const sql =
    `SELECT set_config('app.tenant_id', '${DEMO_TENANT}', false);`
    + `INSERT INTO agentos.business_state (tenant_id, state_key, state_value)`
    + ` VALUES ('${DEMO_TENANT}', '${stateKey}', '${value}')`
    + ` ON CONFLICT (tenant_id, state_key) DO UPDATE`
    + ` SET state_value = EXCLUDED.state_value, updated_at = now();`;
  execFileSync(
    'docker',
    ['exec', '-i', DB_CONTAINER, 'psql', '-U', DB_USER, '-d', DB_NAME, '-v', 'ON_ERROR_STOP=1', '-c', sql],
    { stdio: 'pipe' },
  );
}

/**
 * 前后端联调：动作后置校验。
 *
 * 为什么必须连真实后端：回查读取的是数据库里的真实业务状态，
 * 判定逻辑再正确，若读错了租户或状态键，也只有真实链路能暴露。
 */
test('未配置规则时动作成功但明确标注未校验', async ({ page, request }) => {
  await login(page);
  const token = await page.evaluate(() => window.localStorage.getItem('agentos.session'));
  const headers = { [SESSION_HEADER]: token as string };
  const actionId = `E2eAction-${Date.now()}`;

  // 确保是「未配置」状态。
  await request.delete(`${BASE}/action-governance/postconditions/${actionId}`, { headers });

  const response = await request.post(`${BASE}/bridge/action`, {
    headers,
    data: {
      actionId,
      idempotencyKey: `idem-${Date.now()}`,
      parameters: { customerId: 'C001' },
    },
  });

  expect(response.status()).toBe(200);
  const body = await response.json();
  // 关键：动作成功，但结论必须是 NOT_CONFIGURED，不能被读成「已验证」。
  expect(body.result.postcondition_verdict).toBe('NOT_CONFIGURED');
});

test('配置规则后回查一致 → VERIFIED；不一致 → 422', async ({ page, request }) => {
  await login(page);
  const token = await page.evaluate(() => window.localStorage.getItem('agentos.session'));
  const headers = { [SESSION_HEADER]: token as string };
  const actionId = `E2eAction-${Date.now()}`;
  const stateKey = `e2e:${actionId}:level`;

  // 业务系统侧的真实状态是 VIP。
  seedState(stateKey, 'VIP');

  const save = await request.put(`${BASE}/action-governance/postconditions/${actionId}`, {
    headers,
    data: {
      stateKey,
      expectedValue: 'VIP',
      requirePresent: true,
      compensationAction: 'RevertLevel',
    },
  });
  expect(save.status()).toBe(200);

  const ok = await request.post(`${BASE}/bridge/action`, {
    headers,
    data: { actionId, idempotencyKey: `idem-ok-${Date.now()}`, parameters: { customerId: 'C001' } },
  });
  expect(ok.status()).toBe(200);
  expect((await ok.json()).result.postcondition_verdict).toBe('VERIFIED');

  // 期望值与真实状态不符：必须是 422，而不是带备注的成功。
  await request.put(`${BASE}/action-governance/postconditions/${actionId}`, {
    headers,
    data: {
      stateKey,
      expectedValue: 'SVIP',
      requirePresent: true,
      compensationAction: 'RevertLevel',
    },
  });

  const mismatch = await request.post(`${BASE}/bridge/action`, {
    headers,
    data: {
      actionId,
      idempotencyKey: `idem-bad-${Date.now()}`,
      parameters: { customerId: 'C001' },
    },
  });
  expect(mismatch.status()).toBe(422);
  expect((await mismatch.json()).code).toBe('POSTCONDITION_UNVERIFIED');
});
