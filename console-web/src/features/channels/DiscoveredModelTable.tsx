import { Button, Input, Space, Table } from 'antd';
import { RefreshCw, Search } from 'lucide-react';
import { MAX_IMPORT_MODELS, type DiscoveredModel } from './modelDiscovery';

interface Props {
  rows?: DiscoveredModel[];
  loading: boolean;
  pending: boolean;
  selected: string[];
  select: (keys: React.Key[]) => void;
  search: string;
  setSearch: (value: string) => void;
  count: number;
  latencyMs: number;
  retry: () => unknown;
}
const columns = [{ title: '上游模型 ID', dataIndex: 'id', render: (id: string) => <code>{id}</code> }];

export function DiscoveredModelTable(props: Props) {
  const rowSelection = {
    selectedRowKeys: props.selected,
    onChange: props.select,
    preserveSelectedRowKeys: true,
    getCheckboxProps: (model: DiscoveredModel) => ({
      disabled: props.pending || (props.selected.length >= MAX_IMPORT_MODELS && !props.selected.includes(model.id)),
    }),
  };
  return (
    <>
      <DiscoveryToolbar {...props} />
      <SelectionSummary {...props} />
      <Table
        rowKey="id"
        size="small"
        columns={columns}
        dataSource={props.rows}
        loading={props.loading}
        rowSelection={rowSelection}
        scroll={{ y: 260, x: 500 }}
        pagination={{ pageSize: 10, showSizeChanger: false }}
        locale={{ emptyText: props.search ? '没有匹配的模型' : '上游返回了空模型列表' }}
      />
    </>
  );
}

function DiscoveryToolbar(props: Props) {
  return (
    <div className="table-toolbar">
      <Input
        allowClear
        prefix={<Search size={16} />}
        placeholder="搜索模型 ID"
        value={props.search}
        onChange={(event) => props.setSearch(event.target.value)}
      />
      <Button
        icon={<RefreshCw size={15} />}
        loading={props.loading}
        disabled={props.pending}
        onClick={() => props.retry()}
      >
        重新获取
      </Button>
    </div>
  );
}

function SelectionSummary(props: Props) {
  return (
    <Space wrap style={{ marginBottom: 12 }}>
      <strong>
        已选 {props.selected.length} / {MAX_IMPORT_MODELS}
      </strong>
      <span className="muted">
        获取到 {props.count} 个模型 · {props.latencyMs} ms
      </span>
      {!!props.selected.length && (
        <Button type="link" size="small" disabled={props.pending} onClick={() => props.select([])}>
          清空选择
        </Button>
      )}
    </Space>
  );
}
