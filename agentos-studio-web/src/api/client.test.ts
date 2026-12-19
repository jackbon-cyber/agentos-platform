// d:\myproject\agentos-platform\agentos-studio-web\src\api\client.test.ts
import { describe, expect, it } from 'vitest';
import { toReadableMessage } from './client';

describe('toReadableMessage', () => {
  it('把已知错误码转成中文提示', () => {
    expect(toReadableMessage('IDEMPOTENCY_CONFLICT')).toContain('已执行过');
  });

  it('未知错误码回退到后端消息', () => {
    expect(toReadableMessage('SOMETHING_NEW', '后端说明')).toBe('后端说明');
  });

  it('未知错误码且无后端消息时给出可读兜底', () => {
    expect(toReadableMessage('SOMETHING_NEW')).toContain('SOMETHING_NEW');
  });
});
