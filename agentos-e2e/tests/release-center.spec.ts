// d:\myproject\agentos-platform\agentos-e2e\tests\release-center.spec.ts
import { expect, test } from '@playwright/test';
import { login } from './helpers';

/** 发布端点，与 ReleaseController 保持一致。 */
const RELEASE_ENDPOINT = 'http://localhost:8082/api/agentos/releases';

/** 会话请求头，与前端 client.ts / 后端 SessionTenantFilter 保持一致。 */
const SESSION_HEADER = 'X-AgentOS-Session';

/**
 * 前后端联调：制品发布中心。
 *
 * 为什么一个用例内跑完整链路：发布的价值在于「发布 → 生效 → 回滚 → 恢复」的连续性，
 * 拆成独立用例会失去顺序语义，也无法证明回滚真的回到了上一版本。
 */
test('未认证的发布请求被拒绝', async ({ request }) => {
  const response = await request.post(RELEASE_ENDPOINT, {
    data: {
      artifactId: 'customer-order',
      version: 'V1',
      environment: 'STAGING',
      canaryPercent: 100,
    },
  });
  expect(response.status()).toBe(401);
});

test('发布 → 生效 → 回滚 → 恢复（真实后端与真实租户隔离）', async ({ page, request }) => {
  await login(page);

  // 从浏览器会话取出真实令牌，不伪造会话。
  const token = await page.evaluate(() => window.localStorage.getItem('agentos.session'));
  expect(token).toBeTruthy();
  const headers = { [SESSION_HEADER]: token as string };

  // 用唯一的制品隔离并行/重跑测试的数据。
  const artifactId = `e2e-artifact-${Date.now()}`;

  for (const version of ['V1', 'V2']) {
    const registered = await request.post(`${RELEASE_ENDPOINT}/versions`, {
      headers,
      data: {
        artifactId,
        artifactKind: 'ONTOLOGY',
        version,
        contentRef: `models/${artifactId}/${version}.json`,
        description: `e2e ${version}`,
      },
    });
    expect(registered.status()).toBe(200);
  }

  // 重复登记同一版本必须被拒绝：版本不可覆盖。
  const duplicate = await request.post(`${RELEASE_ENDPOINT}/versions`, {
    headers,
    data: {
      artifactId,
      artifactKind: 'ONTOLOGY',
      version: 'V1',
      contentRef: 'other',
    },
  });
  expect(duplicate.status()).toBe(409);

  const firstRelease = await request.post(RELEASE_ENDPOINT, {
    headers,
    data: { artifactId, version: 'V1', environment: 'STAGING', canaryPercent: 20 },
  });
  expect(firstRelease.status()).toBe(200);

  const currentAfterV1 = await request.get(
    `${RELEASE_ENDPOINT}/current?artifactId=${artifactId}&environment=STAGING`,
    { headers },
  );
  expect(currentAfterV1.status()).toBe(200);
  expect((await currentAfterV1.json()).version).toBe('V1');

  const secondRelease = await request.post(RELEASE_ENDPOINT, {
    headers,
    data: { artifactId, version: 'V2', environment: 'STAGING', canaryPercent: 100 },
  });
  expect(secondRelease.status()).toBe(200);

  const currentAfterV2 = await request.get(
    `${RELEASE_ENDPOINT}/current?artifactId=${artifactId}&environment=STAGING`,
    { headers },
  );
  expect((await currentAfterV2.json()).version).toBe('V2');

  const rollback = await request.post(
    `${RELEASE_ENDPOINT}/rollback?artifactId=${artifactId}&environment=STAGING`,
    { headers },
  );
  expect(rollback.status()).toBe(200);
  expect((await rollback.json()).rollback).toBe(true);

  const currentAfterRollback = await request.get(
    `${RELEASE_ENDPOINT}/current?artifactId=${artifactId}&environment=STAGING`,
    { headers },
  );
  expect((await currentAfterRollback.json()).version).toBe('V1');

  const history = await request.get(
    `${RELEASE_ENDPOINT}?artifactId=${artifactId}&environment=STAGING`,
    { headers },
  );
  expect((await history.json()).length).toBe(3);

  // 发布与回滚必须留审计痕迹。
  const audit = await request.get(
    `http://localhost:8082/api/agentos/audit/events?target=${artifactId}`,
    { headers },
  );
  expect(audit.status()).toBe(200);
  const events = (await audit.json()) as Array<{ action: string }>;
  expect(events.map((event) => event.action)).toEqual(
    expect.arrayContaining(['AGENT_PUBLISHED', 'AGENT_ROLLED_BACK']),
  );
});
