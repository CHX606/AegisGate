import { Button, Card } from 'antd';
import { Download } from 'lucide-react';
import { PageHeader } from '../../layout/PageHeader';
import { QueryError } from '../../layout/QueryError';
import { RequestDetails } from './RequestDetails';
import { RequestTable } from './RequestTable';
import { RequestFiltersBar, RequestPaging } from './RequestFiltersBar';
import { useRequestLogs } from './useRequestLogs';

export default function RequestsPage() {
  const state = useRequestLogs();
  const download = (
    <Button icon={<Download size={16} />} loading={state.exporting} onClick={state.download}>
      导出 CSV
    </Button>
  );
  const filters = {
    filters: state.filters,
    change: state.change,
    models: state.models.data,
    tenants: state.tenants.data,
  };
  const paging = {
    cursors: state.cursors,
    nextCursor: state.query.data?.nextCursor,
    loading: state.query.isFetching,
    change: state.setCursors,
  };
  return (
    <>
      <PageHeader
        title="请求日志"
        description="追踪每次调用的模型、路由、用量和费用，不保存提示词或密钥。"
        actions={download}
      />
      <QueryError error={state.query.error || state.models.error || state.tenants.error} retry={state.retry} />
      <Card>
        <RequestFiltersBar {...filters} />
        <RequestTable rows={state.query.data?.items} loading={state.query.isLoading} onSelect={state.setSelected} />
        <RequestPaging {...paging} />
      </Card>
      <RequestDetails record={state.selected} onClose={() => state.setSelected(null)} />
    </>
  );
}
