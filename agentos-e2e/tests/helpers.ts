// d:\myproject\agentos-platform\agentos-e2e\tests\helpers.ts
import type { Page } from '@playwright/test';

/**
 * 登录并等待进入主界面。
 *
 * 为什么封装：每个用例都需要会话，
 * 重复的登录步骤一旦写错，失败原因会指向业务而不是登录。
 */
export async function login(page: Page): Promise<void> {
  await page.goto('/');
  await page.getByLabel('用户').fill('demo-user');
  await page.getByLabel('IdP 令牌').fill('e2e-idp-token');
  await page.getByRole('button', { name: /登\s*录/ }).click();
  // 登录成功后工作台导航才出现，用它作为成功信号。
  await page.getByTestId('workspace-nav').waitFor();
  // 工作台默认停在 Ontology Studio；其他工作区的用例自行切换。
  await page.getByRole('menuitem', { name: /Ontology Studio/ }).click();
}
