import { useState } from 'react';
import { Button, Drawer, Tooltip } from 'antd';
import { useQueryClient } from '@tanstack/react-query';
import { Outlet, useLocation } from 'react-router-dom';
import { ChevronRight, Menu, RefreshCw } from 'lucide-react';
import { navigation } from './navigation';
import { Sidebar } from './Sidebar';
import { AdminIdentity } from '../auth/AdminIdentity';

export function ConsoleLayout() {
  const [mobile, setMobile] = useState(false);
  const drawer = {
    open: mobile,
    onClose: () => setMobile(false),
    placement: 'left' as const,
    width: 244,
    styles: { body: { padding: 0 } },
    closable: false,
  };
  return (
    <div className="console-shell">
      <aside className="desktop-sidebar">
        <Sidebar />
      </aside>
      <Drawer {...drawer}>
        <Sidebar onNavigate={() => setMobile(false)} />
      </Drawer>
      <main className="main-shell">
        <Topbar openMenu={() => setMobile(true)} />
        <div className="page-content">
          <Outlet />
        </div>
        <footer className="page-footer">
          AegisGate · 统一模型网关<span>数据来自当前实例 · USD</span>
        </footer>
      </main>
    </div>
  );
}

function Topbar({ openMenu }: { openMenu: () => void }) {
  const client = useQueryClient();
  const location = useLocation();
  const title = navigation.find((item) => item.path === location.pathname)?.label || '控制台';
  return (
    <header className="topbar">
      <Button className="mobile-menu" type="text" icon={<Menu size={20} />} onClick={openMenu} aria-label="展开导航" />
      <div className="breadcrumbs">
        <span>工作空间</span>
        <ChevronRight size={14} />
        <strong>{title}</strong>
      </div>
      <div className="topbar-actions">
        <Tooltip title="刷新当前数据">
          <Button
            type="text"
            icon={<RefreshCw size={17} />}
            onClick={() => client.invalidateQueries()}
            aria-label="刷新数据"
          />
        </Tooltip>
        <AdminIdentity />
      </div>
    </header>
  );
}
