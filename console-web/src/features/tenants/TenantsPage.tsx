import { Button, Card } from 'antd';
import { Plus } from 'lucide-react';
import { PageHeader } from '../../layout/PageHeader';
import { QueryError } from '../../layout/QueryError';
import { TableToolbar } from '../../layout/TableToolbar';
import { SecretDialog } from './SecretDialog';
import { TenantEditor } from './TenantEditor';
import { TenantTable } from './TenantTable';
import { useTenants } from './useTenants';

export default function TenantsPage() {
  const state = useTenants();
  const add = (
    <Button type="primary" icon={<Plus size={16} />} onClick={() => state.setEditing(null)}>
      创建租户
    </Button>
  );
  const table = {
    rows: state.rows,
    loading: state.query.isLoading,
    edit: state.setEditing,
    rotate: state.rotate,
    rotating: state.rotating,
  };
  const editor = {
    record: state.editing || null,
    open: state.editing !== undefined,
    pending: state.mutation.isPending,
    onClose: () => state.setEditing(undefined),
    onSave: state.mutation.mutate,
  };
  return (
    <>
      <PageHeader
        title="租户与 API Key"
        description="为应用分配独立身份、Token 配额和请求速率，按租户追踪用量。"
        actions={add}
      />
      <QueryError error={state.query.error} retry={state.query.refetch} />
      <Card>
        <TableToolbar value={state.search} onChange={state.setSearch} placeholder="搜索租户名称或 ID">
          余额为异步持久账本视图
        </TableToolbar>
        <TenantTable {...table} />
      </Card>
      <TenantEditor {...editor} />
      <SecretDialog apiKey={state.secret} onClose={() => state.setSecret('')} />
    </>
  );
}
