import { useState } from 'react';
import { App } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, save } from '../../api/client';
import type { Tenant } from '../../api/types';
import type { TenantValues } from './TenantEditor';

export function useTenants() {
  const [editing, setEditing] = useState<Tenant | null | undefined>();
  const [secret, setSecret] = useState('');
  const [search, setSearch] = useState('');
  const query = useQuery({ queryKey: ['tenants'], queryFn: () => api<Tenant[]>('/tenants') });
  const actions = useTenantSave(editing, () => setEditing(undefined), setSecret);
  const rotation = useKeyRotation(setSecret);
  const rows = query.data?.filter((row) => `${row.name} ${row.id}`.toLowerCase().includes(search.toLowerCase()));
  return { editing, setEditing, secret, setSecret, search, setSearch, query, rows, ...actions, ...rotation };
}

function useTenantSave(editing: Tenant | null | undefined, close: () => void, setSecret: (value: string) => void) {
  const { message } = App.useApp();
  const client = useQueryClient();
  const mutation = useMutation({
    mutationFn: (values: TenantValues) => {
      const body = editing
        ? { name: values.name, enabled: values.enabled, qpsLimit: values.qpsLimit }
        : { name: values.name, tokenBalance: values.tokenBalance, qpsLimit: values.qpsLimit };
      return save<{ apiKey?: string }>(`/tenants${editing ? `/${editing.id}` : ''}`, body, editing ? 'PUT' : 'POST');
    },
    onSuccess: (result) => {
      close();
      client.invalidateQueries({ queryKey: ['tenants'] });
      if (result.apiKey) setSecret(result.apiKey);
      else message.success('租户已保存');
    },
    onError: (error) => message.error(error.message),
  });
  return { mutation };
}

function useKeyRotation(setSecret: (value: string) => void) {
  const [rotating, setRotating] = useState('');
  const { message } = App.useApp();
  const rotate = async (row: Tenant) => {
    setRotating(row.id);
    try {
      const result = await save<{ apiKey: string }>(`/tenants/${row.id}/rotate-key`, {});
      setSecret(result.apiKey);
    } catch (error) {
      message.error((error as Error).message);
    } finally {
      setRotating('');
    }
  };
  return { rotating, rotate };
}
