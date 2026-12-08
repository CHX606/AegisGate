import { lazy, Suspense } from 'react';
import { Spin } from 'antd';
import { Navigate, Route, Routes } from 'react-router-dom';
import { useAuth } from './auth/context';
import { LoginPage } from './auth/LoginPage';
import { ConsoleLayout } from './layout/ConsoleLayout';

const OverviewPage = lazy(() => import('./features/overview/OverviewPage'));
const ModelsPage = lazy(() => import('./features/models/ModelsPage'));
const ChannelsPage = lazy(() => import('./features/channels/ChannelsPage'));
const RequestsPage = lazy(() => import('./features/requests/RequestsPage'));
const TenantsPage = lazy(() => import('./features/tenants/TenantsPage'));
const StorePage = lazy(() => import('./features/store/StorePage'));
const OrdersPage = lazy(() => import('./features/orders/OrdersPage'));
const PlaygroundPage = lazy(() => import('./features/playground/PlaygroundPage'));

export default function ConsoleApp() {
  const auth = useAuth();
  if (auth.loading)
    return (
      <div className="full-loading">
        <Spin size="large" />
        <span>正在连接 AegisGate…</span>
      </div>
    );
  if (!auth.authenticated) return <LoginPage />;
  return (
    <Suspense
      fallback={
        <div className="full-loading">
          <Spin size="large" />
        </div>
      }
    >
      <Routes>
        <Route element={<ConsoleLayout />}>
          <Route index element={<OverviewPage />} />
          <Route path="models" element={<ModelsPage />} />
          <Route path="channels" element={<ChannelsPage />} />
          <Route path="requests" element={<RequestsPage />} />
          <Route path="tenants" element={<TenantsPage />} />
          <Route path="store" element={<StorePage />} />
          <Route path="orders" element={<OrdersPage />} />
          <Route path="playground" element={<PlaygroundPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Route>
      </Routes>
    </Suspense>
  );
}
