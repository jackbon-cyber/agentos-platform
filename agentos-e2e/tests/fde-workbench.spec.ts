// d:\myproject\agentos-platform\agentos-e2e\tests\fde-workbench.spec.ts
import { expect, test } from '@playwright/test';
import { login } from './helpers';

/** 八个工作区，与 workspace-registry 保持一致。 */
const WORKSPACES = [
  'Ontology Studio',
  'Integration Hub',
  'Agent Studio',
  'Action Studio',
  'Evaluation Lab',
  'Governance Center',
  'Release Center',
  'Observability',
];

/**
 * 前后端联调：统一工作台。
 *
 * 为什么遍历全部八个工作区：工作台的价值在于「一处可达」，
 * 只测其中一个无法证明另外七个不是死链。
 */
test('八个工作区全部可达且未接入的给出原因', async ({ page }) => {
  await login(page);

  for (const label of WORKSPACES) {
    await page.getByRole('menuitem', { name: new RegExp(label) }).click();
    await expect(page.getByRole('heading', { name: label, exact: true })).toBeVisible();
  }

  // Integration Hub 没有后端端点：必须说明原因，而不是显示假数据。
  await page.getByRole('menuitem', { name: /Integration Hub/ }).click();
  await expect(page.getByTestId('workspace-unavailable')).toBeVisible();
});

/**
 * 展开版本下拉。
 *
 * 为什么用 force：选中值渲染成覆盖层，Playwright 的可操作性检查
 * 判定输入框被遮挡而无限重试；真实用户点的是同一位置，行为等价。
 */
async function openVersionDropdown(page: import('@playwright/test').Page) {
  await page.getByRole('combobox', { name: '发布版本' }).click({ force: true });
}

test('Release Center 工作区可完成真实发布与回滚', async ({ page }) => {  await login(page);
  await page.getByRole('menuitem', { name: /Release Center/ }).click();

  const artifactId = `wb-artifact-${Date.now()}`;

  // 等待该制品的数据加载完成，避免在请求返回前填写表单被覆盖。
  await page.getByLabel('制品').fill(artifactId);
  await page.getByRole('button', { name: /刷\s*新/ }).click();
  await expect(page.getByTestId('no-current-release')).toBeVisible();

  const versionInput = page.getByLabel('版本号');
  await versionInput.fill('V1');
  await page.getByLabel('内容引用').fill(`models/${artifactId}/V1.json`);
  await page.getByRole('button', { name: /登\s*记/ }).click();

  // 登记后版本出现在发布下拉里。
  // 选中项会覆盖输入框，普通点击会被拦截，因此用 force 直接点输入框展开。
  await openVersionDropdown(page);
  await page.locator('.ant-select-dropdown').getByTitle('V1（ONTOLOGY）').click();
  await page.getByRole('button', { name: /发\s*布/ }).click();

  await expect(page.getByText('灰度 100%')).toBeVisible();

  // 第二个版本才能回滚。
  await versionInput.fill('V2');
  await page.getByLabel('内容引用').fill(`models/${artifactId}/V2.json`);
  await page.getByRole('button', { name: /登\s*记/ }).click();
  await openVersionDropdown(page);
  await page.locator('.ant-select-dropdown').getByTitle('V2（ONTOLOGY）').click();
  await page.getByRole('button', { name: /发\s*布/ }).click();

  await expect(page.getByText('V2', { exact: true }).first()).toBeVisible();

  const rollback = page.getByRole('button', { name: /回\s*滚/ });
  await expect(rollback).toBeEnabled();
  await rollback.click();

  // 回滚后生效版本回到 V1，并出现回滚标记。
  await expect(page.getByText('回滚记录')).toBeVisible();
});
