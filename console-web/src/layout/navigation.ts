import { Activity, Box, CircleDollarSign, FlaskConical, KeyRound, LayoutDashboard, Network, ShoppingBag } from 'lucide-react';

export const navigation = [
  { path: '/', label: '总览', icon: LayoutDashboard },
  { path: '/models', label: '模型与别名', icon: Box },
  { path: '/channels', label: '上游渠道', icon: Network },
  { path: '/requests', label: '请求日志', icon: Activity },
  { path: '/tenants', label: '租户与 API Key', icon: KeyRound },
  { path: '/store', label: '商城', icon: ShoppingBag },
  { path: '/orders', label: '订单管理', icon: CircleDollarSign },
  { path: '/playground', label: '模型体验', icon: FlaskConical },
];
