// d:\myproject\agentos-platform\agentos-e2e\tests\bridge-context.spec.ts
import { expect, test } from '@playwright/test';

/**
 * 前后端联调：上下文成功路径。
 *
 * 断言的是「页面真的显示了后端返回的内容」，而不是仅仅没有报错。
 */
test('提交任务后展示语义子图、规则与证据', async ({ page }) => {
  await page.goto('/');

  await page.getByLabel('租户').fill('t-1');
  await page.getByLabel('Workspace').fill('ws-a');
  await page.getByLabel('任务').fill('查询高风险客户订单');

  await page.getByRole('button', { name: /构建上下文/ }).click();

  // 阶段列表来自后端 ContextPipeline 的真实执行结果。
  await expect(page.getByText('PERMISSION_FILTERING')).toBeVisible();
  await expect(page.getByTestId('object-table')).toBeVisible();
  await expect(page.getByTestId('evidence-list')).toBeVisible();
  await expect(page.getByTestId('error-alert')).toHaveCount(0);
});
