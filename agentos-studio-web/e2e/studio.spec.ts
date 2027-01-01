// d:\myproject\agentos-platform\agentos-studio-web\e2e\studio.spec.ts
import { expect, test } from '@playwright/test';

/**
 * 浏览器 E2E：真实浏览器驱动真实后端进程（demo 登录模式）。
 * 前置：后端 8082 与前端 dev 5174 已启动；失败截图由 Playwright 自动留存。
 */
test('登录→评估实验室运行→灰度路由→集成连通性全流', async ({ page }) => {
  await page.goto('/');

  // 登录（默认 demo-user 已填）
  await page.getByRole('button', { name: /登\s*录/ }).click();
  await expect(page.getByTestId('workspace-nav')).toBeVisible({ timeout: 30_000 });

  // Evaluation Lab：运行评估
  await page.getByRole('menuitem', { name: /Evaluation Lab/ }).click();
  await page.getByRole('button', { name: /运行评估/ }).click();
  await expect(page.getByTestId('eval-current-run')).toBeVisible({ timeout: 30_000 });
  await page.screenshot({ path: 'test-results/eval-lab.png' });

  // Release Center：灰度路由只读查询
  await page.getByRole('menuitem', { name: /Release Center/ }).click();
  await page.getByRole('button', { name: /查询路由/ }).click();
  // 错误提示同时渲染可读消息与错误码两个元素，须用 first() 避免 strict mode violation。
  await expect(
    page.getByText(/命中版本|RELEASE_VERSION_NOT_FOUND|制品版本不存在/).first(),
  ).toBeVisible({
    timeout: 30_000,
  });
  await page.screenshot({ path: 'test-results/routing.png' });

  // Integration Hub：登记并真实探测健康端点
  await page.getByRole('menuitem', { name: /Integration Hub/ }).click();
  const registerButton = page.getByRole('button', { name: /登\s*记/ });
  await expect(registerButton).toBeEnabled();
  await registerButton.click();
  await page.getByRole('button', { name: /测试连通性/ }).first().click();
  await expect(page.getByText(/可达|不可达/)).toBeVisible({ timeout: 30_000 });
  await page.screenshot({ path: 'test-results/integration-hub.png' });
});
