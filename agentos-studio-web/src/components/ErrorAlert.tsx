// d:\myproject\agentos-platform\agentos-studio-web\src\components\ErrorAlert.tsx
import { Alert } from 'antd';

/**
 * 错误提示。
 *
 * 为什么单独成组件：错误必须同时给出「码」和「人话」，
 * 只有码时用户无法处置，只有话时排查时无法定位。
 */
export function ErrorAlert({ code, message }: { code: string; message: string }) {
  return (
    <Alert
      data-testid="error-alert"
      type="error"
      showIcon
      message={message}
      description={<code>{code}</code>}
    />
  );
}
