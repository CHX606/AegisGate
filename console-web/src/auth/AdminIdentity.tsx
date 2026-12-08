import { Tooltip } from 'antd';
import { useAuth } from './context';

export function AdminIdentity() {
  const { username } = useAuth();
  return (
    <Tooltip title={`当前管理员：${username}`}>
      <div className="admin-identity">
        <span>{username}</span>
        <div className="avatar" aria-label={`管理员 ${username}`}>
          {username.charAt(0).toUpperCase()}
        </div>
      </div>
    </Tooltip>
  );
}
