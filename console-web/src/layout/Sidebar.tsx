import { App, Button } from 'antd';
import { NavLink } from 'react-router-dom';
import { LogOut, ShieldCheck } from 'lucide-react';
import { useAuth } from '../auth/context';
import { navigation } from './navigation';

export function Sidebar({ onNavigate }: { onNavigate?: () => void }) {
  return (
    <div className="sidebar">
      <NavLink to="/" className="brand" onClick={onNavigate}>
        <div className="brand-mark">
          <ShieldCheck size={25} />
        </div>
        <div>
          AegisGate<small>MODEL GATEWAY</small>
        </div>
      </NavLink>
      <div className="nav-caption">工作台</div>
      <nav>
        {navigation.map(({ path, label, icon: Icon }) => (
          <NavLink
            key={path}
            to={path}
            end={path === '/'}
            onClick={onNavigate}
            className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
          >
            <Icon size={18} />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>
      <SidebarFooter />
    </div>
  );
}

function SidebarFooter() {
  const { logout } = useAuth();
  const { message } = App.useApp();
  const signOut = () => logout().catch((error: Error) => message.error(error.message));
  return (
    <div className="sidebar-bottom">
      <Button type="text" className="logout-button" icon={<LogOut size={16} />} onClick={signOut}>
        退出登录
      </Button>
    </div>
  );
}
