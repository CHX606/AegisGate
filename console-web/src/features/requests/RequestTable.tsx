import { Button, Space, Table, Tag, Tooltip } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { RequestLog } from '../../api/types';
import { count, dateTime, duration, money } from '../../api/format';
import { StatusTag } from '../../layout/StatusTag';

interface Props {
  rows?: RequestLog[];
  loading: boolean;
  onSelect: (row: RequestLog) => void;
}
const columns: ColumnsType<RequestLog> = [
  {
    title: '模型 / 渠道',
    dataIndex: 'modelName',
    render: (value, row) => (
      <div className="cell-stack">
        <strong>{value}</strong>
        <small>{row.upstreamNode || '—'}</small>
      </div>
    ),
  },
  {
    title: '状态',
    dataIndex: 'status',
    render: (value, row) => (
      <Space size={0} direction="vertical">
        <StatusTag status={value} />
        {row.fallbackTriggered && (
          <Tag color="blue" bordered={false}>
            已切换
          </Tag>
        )}
      </Space>
    ),
  },
  { title: '租户', dataIndex: 'tenantId' },
  {
    title: '输入 / 输出',
    dataIndex: 'consumeTokens',
    align: 'right',
    render: (_, row) => (
      <Tooltip title={`合计 ${count(row.consumeTokens)} Token`}>
        <span className="tabular">
          {count(row.promptTokens)} / {count(row.completionTokens)}
        </span>
      </Tooltip>
    ),
  },
  { title: '耗时', dataIndex: 'latencyMs', align: 'right', render: duration },
  {
    title: '费用 (USD)',
    dataIndex: 'costAmount',
    align: 'right',
    render: (value) => <strong className="tabular">{money(value)}</strong>,
  },
];

export function RequestTable({ rows, loading, onSelect }: Props) {
  const idColumn: ColumnsType<RequestLog>[number] = {
    title: '请求 / 时间',
    dataIndex: 'requestId',
    width: 190,
    render: (value, row) => (
      <div className="cell-stack">
        <Button className="id-button" type="link" onClick={() => onSelect(row)}>
          {value.slice(0, 16)}…
        </Button>
        <small>{dateTime(row.createdAt)}</small>
      </div>
    ),
  };
  return (
    <Table
      rowKey="id"
      dataSource={rows}
      loading={loading}
      pagination={false}
      scroll={{ x: 1100 }}
      columns={[idColumn, ...columns]}
    />
  );
}
