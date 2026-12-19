// d:\myproject\agentos-platform\agentos-e2e\playwright.config.ts
import { defineConfig, devices } from '@playwright/test';

/**
 * 前后端联调配置。
 *
 * 为什么由 Playwright 负责拉起前后端：联调的价值在于「真实浏览器 + 真实后端」，
 * 若由人工分别启动，CI 上一定会出现只跑了其中一半的情况。
 *
 * 健康检查用 bridge 端点的 GET：该端点只接受 POST，返回 405 即证明端口已就绪，
 * 无需为测试额外引入 actuator。
 */
export default defineConfig({
  testDir: './tests',
  timeout: 120_000,
  expect: { timeout: 20_000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: 'http://localhost:5174',
    // 成功运行也保留 trace：门禁要求「可核查的留证」，
    // 只在失败时保留会让通过的用例无法复核。
    trace: 'on',
    screenshot: 'only-on-failure',
  },
  projects: [
    // 使用系统已安装的 Chrome：避免在 CI/离线环境重复下载浏览器二进制。
    { name: 'chromium', use: { ...devices['Desktop Chrome'], channel: 'chrome' } },
  ],
  webServer: [
    {
      // 先打包再以可执行 jar 启动：与生产部署方式一致，
      // 也避免在聚合工程根目录下解析不到 spring-boot 插件前缀。
      // 走脚本而不是内联命令：JDK 路径与端口集中一处，部署文档也复用同一脚本。
      command:
        'powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/start-backend.ps1',
      url: 'http://localhost:8082/api/agentos/health',
      reuseExistingServer: true,
      timeout: 240_000,
      cwd: '..',
    },
    {
      command: 'npm run dev',
      url: 'http://localhost:5174',
      reuseExistingServer: true,
      timeout: 120_000,
      cwd: '../agentos-studio-web',
    },
  ],
});
