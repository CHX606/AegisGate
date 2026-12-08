import { useState } from 'react';
import { App } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, save } from '../../api/client';
import type { Channel, ModelAlias } from '../../api/types';
import type { ModelValues } from './ModelEditor';

export function useModels() {
  const [search, setSearch] = useState('');
  const [editing, setEditing] = useState<ModelAlias | null | undefined>();
  const query = useQuery({ queryKey: ['models'], queryFn: () => api<ModelAlias[]>('/models') });
  const channels = useQuery({ queryKey: ['channels'], queryFn: () => api<Channel[]>('/channels') });
  const actions = useModelActions(editing, () => setEditing(undefined));
  const rows = query.data?.filter((row) =>
    `${row.alias} ${row.displayName}`.toLowerCase().includes(search.toLowerCase()),
  );
  const retry = () => {
    query.refetch();
    channels.refetch();
  };
  return { search, setSearch, editing, setEditing, query, channels, rows, retry, ...actions };
}

function useModelActions(editing: ModelAlias | null | undefined, close: () => void) {
  const client = useQueryClient();
  const { message } = App.useApp();
  const refresh = () => client.invalidateQueries({ queryKey: ['models'] });
  const mutation = useMutation({
    mutationFn: (values: ModelValues) =>
      save(`/models${editing ? `/${editing.id}` : ''}`, values, editing ? 'PUT' : 'POST'),
    onSuccess: () => {
      close();
      refresh();
      message.success('模型配置已保存');
    },
    onError: (error) => message.error(error.message),
  });
  const remove = async (record: ModelAlias) => {
    try {
      await api(`/models/${record.id}`, { method: 'DELETE' });
      await refresh();
      message.success('模型已删除');
    } catch (error) {
      message.error((error as Error).message);
    }
  };
  return { mutation, remove };
}
