import React from 'react';
import ReactDOM from 'react-dom/client';
import { App, ConfigProvider } from 'antd';
import zhCN from 'antd/locale/zh_CN';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter } from 'react-router-dom';
import { AuthProvider } from './auth/AuthProvider';
import ConsoleApp from './App';
import 'antd/dist/reset.css';
import '@fontsource-variable/noto-sans-sc/wght.css';
import './styles/base.css';
import './styles/layout.css';
import './styles/features.css';
import './styles/login.css';

const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 15_000 } } });
const theme = {
  token: {
    colorPrimary: '#315bff',
    borderRadius: 9,
    fontFamily: 'var(--font-ui)',
    colorText: '#17243d',
    colorBorder: '#e5eaf2',
    controlHeight: 36,
  },
};

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <ConfigProvider locale={zhCN} theme={theme}>
      <App>
        <QueryClientProvider client={client}>
          <BrowserRouter>
            <AuthProvider>
              <ConsoleApp />
            </AuthProvider>
          </BrowserRouter>
        </QueryClientProvider>
      </App>
    </ConfigProvider>
  </React.StrictMode>,
);
