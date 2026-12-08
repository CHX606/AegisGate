import { Button, Card } from 'antd';
import { Plus } from 'lucide-react';
import { PageHeader } from '../../layout/PageHeader';
import { QueryError } from '../../layout/QueryError';
import { TableToolbar } from '../../layout/TableToolbar';
import { ModelEditor } from './ModelEditor';
import { ModelTable } from './ModelTable';
import { useModels } from './useModels';

export default function ModelsPage() {
  const state = useModels();
  const editor = {
    record: state.editing || null,
    open: state.editing !== undefined,
    channels: state.channels.data || [],
    pending: state.mutation.isPending,
    onClose: () => state.setEditing(undefined),
    onSave: state.mutation.mutate,
  };
  const add = (
    <Button type="primary" icon={<Plus size={16} />} onClick={() => state.setEditing(null)}>
      新增模型
    </Button>
  );
  return (
    <>
      <PageHeader title="模型与别名" description="对客户端保持统一名称，灵活切换底层模型与计费价格。" actions={add} />
      <QueryError error={state.query.error || state.channels.error} retry={state.retry} />
      <Card>
        <TableToolbar value={state.search} onChange={state.setSearch} placeholder="搜索模型别名或名称">
          {state.query.data?.length || 0} 个模型 · 价格单位 USD / 百万 Token
        </TableToolbar>
        <ModelTable
          rows={state.rows}
          loading={state.query.isLoading}
          channels={editor.channels}
          edit={state.setEditing}
          remove={state.remove}
        />
      </Card>
      <ModelEditor {...editor} />
    </>
  );
}
