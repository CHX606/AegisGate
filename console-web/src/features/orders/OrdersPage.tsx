import { useState } from 'react';
import { Card, Select, Table, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { dateTime } from '../../api/format';
import type { Order } from '../../api/types';
import { PageHeader } from '../../layout/PageHeader';
import { QueryError } from '../../layout/QueryError';
import { StatusTag } from '../../layout/StatusTag';

const statuses = [
  { value: 'UNPAID', label: '待支付' },
  { value: 'PAID', label: '已支付' },
  { value: 'CLOSED', label: '已关闭' },
];
const columns: ColumnsType<Order> = [
  {
    title: '订单 ID',
    dataIndex: 'orderId',
    render: (value: string) => (
      <Typography.Text code copyable>
        {value}
      </Typography.Text>
    ),
  },
  { title: '租户 ID', dataIndex: 'userId' },
  { title: '活动 ID', dataIndex: 'voucherId' },
  { title: '状态', dataIndex: 'status', render: (value: string) => <StatusTag status={value} /> },
  { title: '版本', dataIndex: 'version' },
  { title: '创建时间', dataIndex: 'createdAt', render: dateTime },
];

export default function OrdersPage() {
  const [status, setStatus] = useState<string>();
  const query = useQuery({
    queryKey: ['orders'],
    queryFn: () => api<Order[]>('/orders?limit=100'),
    refetchInterval: 15000,
  });
  const select = {
    allowClear: true,
    placeholder: '所有订单状态',
    value: status,
    onChange: setStatus,
    style: { width: 180 },
    options: statuses,
  };
  const rows = query.data?.filter((row) => !status || row.status === status);
  return (
    <>
      <PageHeader title="订单管理" description="查看订单及支付、超时关闭状态。演示支付不会扣款或充值。" />
      <QueryError error={query.error} retry={query.refetch} />
      <Card>
        <div className="table-toolbar">
          <Select {...select} />
          <span className="muted">最近 100 条订单 · 自动刷新</span>
        </div>
        <Table
          rowKey="orderId"
          loading={query.isLoading}
          dataSource={rows}
          scroll={{ x: 800 }}
          pagination={{ pageSize: 15, showSizeChanger: false }}
          columns={columns}
        />
      </Card>
      <div className="data-note">
        订单由租户 API 发起；未支付订单由延迟队列与到期扫描关闭，已支付订单不会被重复关闭。
      </div>
    </>
  );
}
