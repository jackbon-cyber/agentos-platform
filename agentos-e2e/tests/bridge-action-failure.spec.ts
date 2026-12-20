// d:\myproject\agentos-platform\agentos-e2e\tests\bridge-action-failure.spec.ts
import { expect, test } from '@playwright/test';
import { login } from './helpers';

/**
 * 前后端联调：Action 失败路径。
 *
 * 断言的重点是「失败不能被渲染成成功」：
 * 操作者会依据界面判断业务是否已生效。
 */
test('重复幂等键时展示冲突原因且不展示成功', async ({ page }) => {
  await login(page);
  await page.getByRole('menuitem', { name: /Action Studio/ }).click();

  await page.getByLabel('动作', { exact: true }).fill('ChangeLevel');
  await page.getByLabel('幂等键').fill(`e2e-${Date.now()}`);

  // 第一次执行成功。
  // 超时放宽到覆盖后端冷启动：不能通过「重试点击」来掩盖，
  // 因为同一幂等键的第二次点击本来就会被拒绝，会破坏本用例前提。
  await page.getByRole('button', { name: /执\s*行/ }).click();
  await expect(page.getByTestId('action-success')).toBeVisible({ timeout: 45_000 });

  // 第二次使用同一幂等键，必须被后端拒绝。
  await page.getByRole('button', { name: /执\s*行/ }).click();
  await expect(page.getByTestId('error-alert')).toBeVisible();
  await expect(page.getByText('IDEMPOTENCY_CONFLICT')).toBeVisible();
  await expect(page.getByTestId('action-success')).toHaveCount(0);
});
