import { Button, Popconfirm, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { KeyRound, Pencil } from 'lucide-react';
import { count } from '../../api/format';
import type { Tenant } from '../../api/types';

interface Actions {
  edit: (row: Tenant) => void;
  rotate: (row: Tenant) => void;
  rotating: string;
}
interface Props extends Actions {
  rows?: Tenant[];
  loading: boolean;
}
const columns: ColumnsType<Tenant> = [
  {
    title: '租户',
    dataIndex: 'name',
    render: (value, row) => (
      <div className="cell-stack">
        <strong>{value}</strong>
        <small>ID · {row.id}</small>
      </div>
    ),
  },
  {
    title: 'Token 余额',
    dataIndex: 'tokenBalance',
    align: 'right',
    render: (value) => <span className={`tabular ${value < 0 ? 'negative-value' : ''}`}>{count(value)}</span>,
  },
  { title: '请求上限', dataIndex: 'qpsLimit', align: 'right', render: (value) => `${count(value)} / 秒` },
  {
    title: '状态',
    dataIndex: 'enabled',
    render: (value) => (
      <Tag color={value ? 'success' : 'default'} bordered={false}>
        {value ? '已启用' : '已停用'}
      </Tag>
    ),
  },
];

export function TenantTable({ rows, loading, ...actions }: Props) {
  const action: ColumnsType<Tenant>[number] = {
    title: '操作',
    width: 170,
    render: (_, row) => <TenantActions row={row} {...actions} />,
  };
  return (
    <Table
      rowKey="id"
      loading={loading}
      dataSource={rows}
      columns={[...columns, action]}
      scroll={{ x: 760 }}
      pagination={{ pageSize: 10, showSizeChanger: false }}
    />
  );
}

function TenantActions({ row, edit, rotate, rotating }: Actions & { row: Tenant }) {
  return (
    <Space>
      <Button type="text" icon={<Pencil size={16} />} aria-label={`编辑 ${row.name}`} onClick={() => edit(row)} />
      <Popconfirm title="轮换 API Key？" description="旧密钥将失效，请同步更新调用方。" onConfirm={() => rotate(row)}>
        <Button type="text" icon={<KeyRound size={15} />} loading={rotating === row.id} disabled={!!rotating}>
          轮换密钥
        </Button>
      </Popconfirm>
    </Space>
  );
}
