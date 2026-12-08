import { Alert, Button } from 'antd';
import { useAuth } from './context';

export function SetupStatus() {
  const auth = useAuth();
  if (auth.setupLoading) return <Alert type="info" showIcon message="正在确认管理员初始化状态…" className="mb-24" />;
  if (!auth.setupError) return null;
  return (
    <Alert
      type="error"
      showIcon
      className="mb-24"
      message="无法确认是否允许首次注册"
      description={auth.setupError}
      action={
        <Button size="small" onClick={() => auth.refreshSetup()}>
          重试
        </Button>
      }
    />
  );
}
