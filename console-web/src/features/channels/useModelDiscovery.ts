import { useState } from 'react';
import { App } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { discoverChannelModels, importChannelModels, MAX_IMPORT_MODELS, type ImportPrices } from './modelDiscovery';

export function useModelDiscovery(channelId: string) {
  const [search, setSearch] = useState('');
  const [selected, setSelected] = useState<string[]>([]);
  const { message } = App.useApp();
  const query = useQuery({
    queryKey: ['channel-models', channelId],
    staleTime: 0,
    refetchOnMount: 'always',
    queryFn: ({ signal }) => discoverChannelModels(channelId, signal),
  });
  const mutation = useImportModels(channelId, selected, () => setSelected([]));
  const select = (keys: React.Key[]) => {
    if (keys.length > MAX_IMPORT_MODELS) {
      message.warning('一次最多选择 200 个模型，请减少选择');
      return;
    }
    setSelected(keys.map(String));
  };
  const rows = query.data?.models.filter((model) => model.id.toLowerCase().includes(search.toLowerCase()));
  return { query, mutation, search, setSearch, selected, select, rows };
}

function useImportModels(channelId: string, selected: string[], clearSelection: () => void) {
  const client = useQueryClient();
  const { message } = App.useApp();
  return useMutation({
    mutationFn: (prices: ImportPrices) => importChannelModels(channelId, selected, prices),
    onSuccess: (result) => {
      clearSelection();
      client.invalidateQueries({ queryKey: ['models'] });
      client.invalidateQueries({ queryKey: ['channels'] });
      message.success(`已创建 ${result.importedCount} 个模型，跳过 ${result.skippedCount} 个同名别名`);
    },
  });
}
