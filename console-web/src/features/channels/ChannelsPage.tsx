import { Button, Card } from 'antd';
import { Plus } from 'lucide-react';
import { PageHeader } from '../../layout/PageHeader';
import { QueryError } from '../../layout/QueryError';
import { TableToolbar } from '../../layout/TableToolbar';
import { ChannelEditor } from './ChannelEditor';
import { ChannelTable } from './ChannelTable';
import { useChannels } from './useChannels';
import { ModelDiscoveryModal } from './ModelDiscoveryModal';

export default function ChannelsPage() {
  const state = useChannels();
  const add = (
    <Button type="primary" icon={<Plus size={16} />} onClick={() => state.setEditing(null)}>
      新增渠道
    </Button>
  );
  const table = {
    rows: state.rows,
    loading: state.query.isLoading,
    edit: state.setEditing,
    remove: state.remove,
    probe: state.probe,
    discover: state.setDiscovering,
    probing: state.probing,
  };
  return (
    <>
      <PageHeader title="上游渠道" description="连接 OpenAI 兼容服务，管理密钥、调度权重与可用状态。" actions={add} />
      <QueryError error={state.query.error} retry={state.query.refetch} />
      <Card>
        <TableToolbar value={state.search} onChange={state.setSearch} placeholder="搜索渠道名称">
          {state.query.data?.length || 0} 个渠道
        </TableToolbar>
        <ChannelTable {...table} />
      </Card>
      <ChannelDialogs state={state} />
    </>
  );
}

function ChannelDialogs({ state }: { state: ReturnType<typeof useChannels> }) {
  const editor = {
    record: state.editing || null,
    open: state.editing !== undefined,
    pending: state.mutation.isPending,
    onClose: () => state.setEditing(undefined),
    onSave: state.mutation.mutate,
  };
  return (
    <>
      <ChannelEditor {...editor} />
      {state.discovering && (
        <ModelDiscoveryModal
          key={state.discovering.id}
          channel={state.discovering}
          close={() => state.setDiscovering(null)}
        />
      )}
    </>
  );
}
