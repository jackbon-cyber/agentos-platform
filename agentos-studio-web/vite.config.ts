// d:\myproject\agentos-platform\agentos-studio-web\vite.config.ts
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [react()],
  server: { port: 5174 },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    exclude: ['**/node_modules/**', '**/e2e/**'],
    // 为什么不是默认的 5s：涉及 antd Select 的用例要经历「点开 → 选项渲染 → 选中 → 提交」，
    // 在低配机器或 CI 上稳定超过 5s 而并非真的失败。放宽上限只是消除误报，
    // 真正的回归仍会由断言捕获。
    testTimeout: 30000,
    hookTimeout: 30000,
  },
});
