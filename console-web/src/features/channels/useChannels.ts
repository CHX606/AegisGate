import { useState } from 'react';
import { App } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, save } from '../../api/client';
import type { Channel, Probe } from '../../api/types';
import type { ChannelValues } from './ChannelEditor';

export function useChannels() {
  const [editing, setEditing] = useState<Channel | null | undefined>();
  const [search, setSearch] = useState('');
  const [discovering, setDiscovering] = useState<Channel | null>(null);
  const query = useQuery({ queryKey: ['channels'], queryFn: () => api<Channel[]>('/channels') });
  const actions = useChannelActions(editing, () => setEditing(undefined));
  const probe = useChannelProbe();
  const rows = query.data?.filter((row) => row.name.toLowerCase().includes(search.toLowerCase()));
  return { editing, setEditing, search, setSearch, discovering, setDiscovering, query, rows, ...actions, ...probe };
}

function useChannelActions(editing: Channel | null | undefined, close: () => void) {
  const client = useQueryClient();
  const { message } = App.useApp();
  const refresh = () => client.invalidateQueries({ queryKey: ['channels'] });
  const mutation = useMutation({
    mutationFn: (values: ChannelValues) =>
      save(`/channels${editing ? `/${editing.id}` : ''}`, values, editing ? 'PUT' : 'POST'),
    onSuccess: () => {
      close();
      refresh();
      message.success('渠道已保存');
    },
    onError: (error) => message.error(error.message),
  });
  const remove = async (row: Channel) => {
    try {
      await api(`/channels/${row.id}`, { method: 'DELETE' });
      await refresh();
      message.success('渠道已删除');
    } catch (error) {
      message.error((error as Error).message);
    }
  };
  return { mutation, remove };
}

function useChannelProbe() {
  const [probing, setProbing] = useState('');
  const { modal, message } = App.useApp();
  const probe = async (row: Channel) => {
    setProbing(row.id);
    try {
      const result = await save<Probe>(`/channels/${row.id}/probe`, {});
      modal.info({
        title: `${row.name} · ${result.ok ? '连接成功' : '探测失败'}`,
        content: `${result.message} (HTTP ${result.status} · ${result.latencyMs} ms)。仅请求模型列表，没有生成费用。`,
      });
    } catch (error) {
      message.error((error as Error).message);
    } finally {
      setProbing('');
    }
  };
  return { probing, probe };
}
