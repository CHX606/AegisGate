export interface Channel {
  id: string;
  name: string;
  baseUrl: string;
  hasApiKey: boolean;
  weight: number;
  enabled: boolean;
  createdAt: string;
  updatedAt: string;
}
export interface ModelRoute {
  channelId: string;
  upstreamModel: string;
}
export interface ModelAlias {
  id: string;
  alias: string;
  displayName: string;
  inputPrice: string;
  outputPrice: string;
  enabled: boolean;
  routes: ModelRoute[];
}
export interface Tenant {
  id: string;
  name: string;
  enabled: boolean;
  tokenBalance: number;
  frozenBalance?: number;
  qpsLimit: number;
  version?: number;
}
export interface RequestLog {
  id: string;
  requestId: string;
  tenantId: string;
  modelName: string;
  upstreamModel: string;
  upstreamNode: string;
  promptTokens: number;
  completionTokens: number;
  consumeTokens: number;
  costAmount: string;
  currency: string;
  status: string;
  httpStatus: number;
  latencyMs: number;
  ttftMs: number;
  fallbackTriggered: boolean;
  errorCode?: string;
  createdAt: string;
}
export interface RequestPage {
  items: RequestLog[];
  nextCursor: string | null;
}
export interface UsageGroup {
  name: string;
  requests: number;
  totalTokens: number;
  totalCost: string;
}
export interface DailyUsage {
  date: string;
  requests: number;
  totalTokens: number;
  totalCost: string;
}
export interface Overview {
  summary: {
    requests: number;
    promptTokens: number;
    completionTokens: number;
    totalTokens: number;
    totalCost: string;
    successRate: number;
    avgLatencyMs: number;
    avgTtftMs: number;
  };
  daily: DailyUsage[];
  byModel: UsageGroup[];
  byChannel: UsageGroup[];
}
export interface Order {
  orderId: string;
  userId: string;
  voucherId: string;
  status: string;
  version: number;
  createdAt: string;
}
export interface Session {
  authenticated: boolean;
  csrfToken: string;
  username: string;
}
export interface Probe {
  ok: boolean;
  status: number;
  latencyMs: number;
  message: string;
}
