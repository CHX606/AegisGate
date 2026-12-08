import { Button, Popconfirm, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { Pencil, Trash2 } from 'lucide-react';
import type { Channel, ModelAlias } from '../../api/types';

interface Props {
  rows?: ModelAlias[];
  loading: boolean;
  channels: Channel[];
  edit: (row: ModelAlias) => void;
  remove: (row: ModelAlias) => void;
}
const price = (value: string) => `$${Number(value).toLocaleString('en-US', { maximumFractionDigits: 6 })}`;
const modelColumn: ColumnsType<ModelAlias>[number] = {
  title: '模型',
  dataIndex: 'alias',
  render: (value, row) => (
    <div className="cell-stack">
      <strong>{row.displayName}</strong>
      <code>{value}</code>
    </div>
  ),
};
const priceColumns: ColumnsType<ModelAlias> = [
  { title: '输入单价', dataIndex: 'inputPrice', align: 'right', render: price },
  { title: '输出单价', dataIndex: 'outputPrice', align: 'right', render: price },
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

export function ModelTable({ rows, loading, channels, edit, remove }: Props) {
  const columns: ColumnsType<ModelAlias> = [
    modelColumn,
    { title: '上游路由', dataIndex: 'routes', render: (routes) => <RouteTags routes={routes} channels={channels} /> },
    ...priceColumns,
    { title: '操作', width: 100, render: (_, row) => <ModelActions row={row} edit={edit} remove={remove} /> },
  ];
  return (
    <Table
      rowKey="id"
      loading={loading}
      dataSource={rows}
      columns={columns}
      scroll={{ x: 900 }}
      pagination={{ pageSize: 10, showSizeChanger: false }}
    />
  );
}

function RouteTags({ routes, channels }: { routes: ModelAlias['routes']; channels: Channel[] }) {
  return (
    <div className="route-tags">
      {routes.map((route) => (
        <Tag key={route.channelId}>
          {channels.find((channel) => channel.id === route.channelId)?.name || route.channelId} / {route.upstreamModel}
        </Tag>
      ))}
    </div>
  );
}

function ModelActions({ row, edit, remove }: Pick<Props, 'edit' | 'remove'> & { row: ModelAlias }) {
  return (
    <Space>
      <Button type="text" icon={<Pencil size={16} />} aria-label={`编辑 ${row.alias}`} onClick={() => edit(row)} />
      <Popconfirm title="删除此模型别名？" description="使用此别名的新请求将无法路由。" onConfirm={() => remove(row)}>
        <Button type="text" danger icon={<Trash2 size={16} />} aria-label={`删除 ${row.alias}`} />
      </Popconfirm>
    </Space>
  );
}
