import { Badge, Card, Empty, Table, Tag } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { ArrowUpRight } from 'lucide-react';
import { api } from '../../api/client';
import { count, money } from '../../api/format';
import type { RequestPage } from '../../api/types';
import { QueryError } from '../../layout/QueryError';
import { StatusTag } from '../../layout/StatusTag';

interface NodeStatus {
  name: string;
  state: string;
  requests60s: number;
  failures60s: number;
  weight: number;
}
interface SystemState {
  nodes?: NodeStatus[];
  gateway?: Record<string, unknown>;
  error?: string;
}

export function RecentRequests({ days }: { days: number }) {
  const query = useQuery({
    queryKey: ['recent-requests', days],
    queryFn: () => api<RequestPage>(`/requests?limit=5&days=${days}`),
    refetchInterval: 15000,
  });
  return (
    <Card
      title="最近请求"
      extra={
        <Link to="/requests" className="subtle-link">
          全部记录 <ArrowUpRight size={14} />
        </Link>
      }
      className="compact-table-card"
    >
      <QueryError error={query.error} retry={query.refetch} />
      <Table
        rowKey="id"
        size="small"
        loading={query.isLoading}
        dataSource={query.data?.items}
        pagination={false}
        scroll={{ x: 480 }}
        columns={[
          {
            title: '模型',
            dataIndex: 'modelName',
            render: (name: string) => <span className="table-strong">{name}</span>,
          },
          { title: '状态', dataIndex: 'status', render: (value: string) => <StatusTag status={value} /> },
          { title: 'Token', dataIndex: 'consumeTokens', align: 'right', render: count },
          { title: '花费', dataIndex: 'costAmount', align: 'right', render: money },
        ]}
      />
    </Card>
  );
}

export function SystemStatus() {
  const query = useQuery({ queryKey: ['system'], queryFn: () => api<SystemState>('/system'), refetchInterval: 10000 });
  const nodes = query.data?.nodes || [];
  return (
    <Card title="渠道实时状态" extra={<Tag bordered={false}>60 秒窗口</Tag>}>
      <QueryError error={query.error} retry={query.refetch} />
      {!query.isLoading && !nodes.length && (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="暂无运行状态，网关可能尚未就绪" />
      )}
      <div className="node-list">
        {nodes.map((node) => (
          <div key={node.name} className="node-row">
            <div className={`node-indicator ${node.state === 'healthy' ? 'healthy' : 'cooldown'}`} />
            <div>
              <strong>{node.name}</strong>
              <span>
                请求 {count(node.requests60s)} · 失败 {count(node.failures60s)}
              </span>
            </div>
            <Badge
              status={node.state === 'healthy' ? 'success' : 'warning'}
              text={node.state === 'healthy' ? '可路由' : '冷却中'}
            />
          </div>
        ))}
      </div>
      <p className="system-note">状态来自网关熔断器；可路由状态不代表已完成真实供应商连通测试。</p>
    </Card>
  );
}
