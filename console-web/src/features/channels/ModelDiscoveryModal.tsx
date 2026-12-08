import { Alert, Form, Modal } from 'antd';
import type { Channel } from '../../api/types';
import { QueryError } from '../../layout/QueryError';
import { DiscoveredModelTable } from './DiscoveredModelTable';
import { ModelImportPricing, ModelImportSuccess } from './ModelImportPricing';
import { useModelDiscovery } from './useModelDiscovery';
import type { ImportPrices } from './modelDiscovery';

export function ModelDiscoveryModal({ channel, close }: { channel: Channel; close: () => void }) {
  const [form] = Form.useForm<ImportPrices>();
  const state = useModelDiscovery(channel.id);
  const pending = state.mutation.isPending;
  const modal = {
    title: `${channel.name} · 获取模型`,
    open: true,
    width: 800,
    onCancel: close,
    onOk: () => form.submit(),
    okText: `导入选中模型 (${state.selected.length})`,
    confirmLoading: pending,
    okButtonProps: { disabled: !state.selected.length || !!state.query.error || state.query.isFetching },
    cancelButtonProps: { disabled: pending },
    closable: !pending,
    maskClosable: !pending,
    destroyOnHidden: true,
  };
  return (
    <Modal {...modal}>
      <ChannelAvailability enabled={channel.enabled} />
      <ModelImportSuccess result={state.mutation.data} close={close} />
      <QueryError error={state.query.error} retry={state.query.refetch} />
      <ImportError error={state.mutation.error} />
      {!state.query.error && <ModelDiscoveryBody state={state} />}
      <Form
        form={form}
        layout="vertical"
        initialValues={{ inputPrice: '0', outputPrice: '0' }}
        onFinish={state.mutation.mutate}
        disabled={pending}
        requiredMark={false}
      >
        <ModelImportPricing />
      </Form>
    </Modal>
  );
}

function ChannelAvailability({ enabled }: { enabled: boolean }) {
  if (enabled) return null;
  return <Alert className="mb-24" type="info" showIcon message="当前渠道已停用，导入后需启用渠道才能调用" />;
}

function ImportError({ error }: { error: Error | null }) {
  if (!error) return null;
  return (
    <Alert className="mb-24" type="error" showIcon message="模型导入失败，可调整后重试" description={error.message} />
  );
}

function ModelDiscoveryBody({ state }: { state: ReturnType<typeof useModelDiscovery> }) {
  const props = {
    rows: state.rows,
    loading: state.query.isFetching,
    pending: state.mutation.isPending,
    selected: state.selected,
    select: state.select,
    search: state.search,
    setSearch: state.setSearch,
    count: state.query.data?.count || 0,
    latencyMs: state.query.data?.latencyMs || 0,
    retry: state.query.refetch,
  };
  return <DiscoveredModelTable {...props} />;
}
