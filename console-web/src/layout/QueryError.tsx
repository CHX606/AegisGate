import { Alert, Button } from 'antd';

export function QueryError({ error, retry }: { error: Error | null; retry: () => unknown }) {
  if (!error) return null;
  return (
    <Alert
      className="mb-24"
      type="error"
      showIcon
      message="数据加载失败"
      description={error.message}
      action={
        <Button size="small" onClick={() => retry()}>
          重试
        </Button>
      }
    />
  );
}
