import { useState } from 'react';
import { App } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { api, queryString } from '../../api/client';
import type { ModelAlias, RequestLog, RequestPage, Tenant } from '../../api/types';
import { exportRequests } from './export';

export interface RequestFilters {
  days: number;
  model?: string;
  status?: string;
  tenantId?: string;
}

export function useRequestLogs() {
  const [filters, setFilters] = useState<RequestFilters>({ days: 7 });
  const [cursors, setCursors] = useState(['']);
  const [selected, setSelected] = useState<RequestLog | null>(null);
  const params = queryString({ ...filters, cursor: cursors.at(-1), limit: 20 });
  const query = useQuery({ queryKey: ['requests', params], queryFn: () => api<RequestPage>(`/requests?${params}`) });
  const models = useQuery({ queryKey: ['models'], queryFn: () => api<ModelAlias[]>('/models') });
  const tenants = useQuery({ queryKey: ['tenants'], queryFn: () => api<Tenant[]>('/tenants') });
  const download = useCsvExport(filters);
  const change = (next: Partial<RequestFilters>) => {
    setFilters({ ...filters, ...next });
    setCursors(['']);
  };
  const retry = () => {
    query.refetch();
    models.refetch();
    tenants.refetch();
  };
  return { filters, cursors, setCursors, selected, setSelected, query, models, tenants, change, retry, ...download };
}

function useCsvExport(filters: RequestFilters) {
  const [exporting, setExporting] = useState(false);
  const { message } = App.useApp();
  const download = async () => {
    setExporting(true);
    try {
      await exportRequests(queryString({ ...filters }));
    } catch (error) {
      message.error((error as Error).message);
    } finally {
      setExporting(false);
    }
  };
  return { exporting, download };
}
