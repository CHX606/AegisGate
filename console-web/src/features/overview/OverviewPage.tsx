import { useState } from 'react';
import { Button, Card, Segmented } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { ArrowUpRight, Zap } from 'lucide-react';
import { api } from '../../api/client';
import type { Overview } from '../../api/types';
import { PageHeader } from '../../layout/PageHeader';
import { QueryError } from '../../layout/QueryError';
import { SpendChart, ModelDistribution } from './SpendCharts';
import { RecentRequests, SystemStatus } from './OperationalPanels';
import { Metrics } from './Metrics';

export default function OverviewPage() {
  const [days, setDays] = useState(7);
  const query = useQuery({
    queryKey: ['overview', days],
    queryFn: () => api<Overview>(`/overview?days=${days}`),
    refetchInterval: 15000,
  });
  return (
    <>
      <PageHeader
        title="总览"
        description="掌握模型调用、Token 用量与每一笔花费。"
        actions={<OverviewActions days={days} onChange={setDays} />}
      />
      <QueryError error={query.error} retry={query.refetch} />
      <Metrics summary={query.data?.summary} days={days} loading={query.isLoading} />
      <OverviewCharts data={query.data} loading={query.isLoading} />
      <div className="operational-grid">
        <RecentRequests days={days} />
        <SystemStatus />
      </div>
      <div className="data-note">
        费用按当前实例的 USD 定价与响应 usage 计算；未完整返回或恢复结算的记录可能使用预估用量。统计异步更新。
      </div>
    </>
  );
}

function OverviewActions({ days, onChange }: { days: number; onChange: (value: number) => void }) {
  const options = [
    { label: '近 7 天', value: 7 },
    { label: '近 30 天', value: 30 },
    { label: '近 90 天', value: 90 },
  ];
  return (
    <>
      <Segmented value={days} onChange={onChange} options={options} />
      <Link to="/playground">
        <Button type="primary" icon={<Zap size={16} />}>
          发起调用
        </Button>
      </Link>
    </>
  );
}

function OverviewCharts({ data, loading }: { data?: Overview; loading: boolean }) {
  const models = (
    <Link to="/models" className="subtle-link">
      管理模型 <ArrowUpRight size={14} />
    </Link>
  );
  return (
    <div className="chart-grid">
      <Card title="花费趋势" extra={<span className="card-caption">USD / 天</span>}>
        <SpendChart rows={data?.daily || []} loading={loading} />
      </Card>
      <Card title="模型花费分布" extra={models}>
        <ModelDistribution rows={data?.byModel || []} loading={loading} />
      </Card>
    </div>
  );
}
