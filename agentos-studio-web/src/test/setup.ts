// d:\myproject\agentos-platform\agentos-studio-web\src\test\setup.ts
import '@testing-library/jest-dom/vitest';

// Ant Design 的响应式组件依赖 matchMedia，jsdom 未实现。
Object.defineProperty(window, 'matchMedia', {
  writable: true,
  value: (query: string) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener: () => {},
    removeListener: () => {},
    addEventListener: () => {},
    removeEventListener: () => {},
    dispatchEvent: () => false,
  }),
});

// crypto.randomUUID 在部分 jsdom 版本中缺失。
if (!globalThis.crypto?.randomUUID) {
  Object.defineProperty(globalThis.crypto, 'randomUUID', {
    value: () => '00000000-0000-4000-8000-000000000000',
  });
}
