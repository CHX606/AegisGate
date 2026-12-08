import { Button, Popconfirm, Space, Table, Tag, Tooltip } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { KeyRound, List, Pencil, Radio, Trash2 } from 'lucide-react';
import type { Channel } from '../../api/types';

interface Actions {
  edit: (row: Channel) => void;
  remove: (row: Channel) => void;
  probe: (row: Channel) => void;
  discover: (row: Channel) => void;
  probing: string;
}
interface Props extends Actions {
  rows?: Channel[];
  loading: boolean;
}
const baseColumns: ColumnsType<Channel> = [
  { title: '渠道名称', dataIndex: 'name', render: (value) => <strong>{value}</strong> },
  { title: '服务地址', dataIndex: 'baseUrl', render: (value) => <code className="muted">{value}</code> },
  {
    title: '密钥',
    dataIndex: 'hasApiKey',
    render: (value) => (
      <Tag icon={<KeyRound size={12} />} bordered={false}>
        {value ? '已安全保存' : '未设置'}
      </Tag>
    ),
  },
  { title: '权重', dataIndex: 'weight' },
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

export function ChannelTable({ rows, loading, ...actions }: Props) {
  const columns: ColumnsType<Channel> = [
    ...baseColumns,
    { title: '操作', width: 250, render: (_, row) => <ChannelActions row={row} {...actions} /> },
  ];
  return (
    <Table
      rowKey="id"
      loading={loading}
      dataSource={rows}
      columns={columns}
      scroll={{ x: 1000 }}
      pagination={{ pageSize: 10, showSizeChanger: false }}
    />
  );
}

function ChannelActions({ row, edit, remove, probe, probing, discover }: Actions & { row: Channel }) {
  const probeButton = {
    type: 'text' as const,
    icon: <Radio size={16} />,
    loading: probing === row.id,
    disabled: !!probing,
    onClick: () => probe(row),
    'aria-label': `探测 ${row.name}`,
  };
  return (
    <Space size={2}>
      <Button type="link" icon={<List size={16} />} onClick={() => discover(row)}>
        获取模型
      </Button>
      <Tooltip title="探测连接">
        <Button {...probeButton} />
      </Tooltip>
      <Button type="text" icon={<Pencil size={16} />} onClick={() => edit(row)} aria-label={`编辑 ${row.name}`} />
      <Popconfirm title="删除此渠道？" description="被模型引用的渠道需要先移除对应路由。" onConfirm={() => remove(row)}>
        <Button type="text" danger icon={<Trash2 size={16} />} aria-label={`删除 ${row.name}`} />
      </Popconfirm>
    </Space>
  );
}
