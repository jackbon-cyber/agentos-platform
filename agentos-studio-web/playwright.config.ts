// d:\myproject\agentos-platform\agentos-studio-web\playwright.config.ts
import { defineConfig } from '@playwright/test';

/**
 * 浏览器 E2E：真实浏览器 + 真实后端进程（后端需先运行于 8082，前端 dev 服务于 5174）。
 * 不以 mock API 冒充：登录会话、租户过滤、真实路由计算均走真实链路。
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 120_000,
  expect: { timeout: 15_000 },
  fullyParallel: false,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env.PLAYWRIGHT_BASE_URL ?? 'http://localhost:5174',
    channel: 'chrome',
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
  outputDir: 'test-results',
});
