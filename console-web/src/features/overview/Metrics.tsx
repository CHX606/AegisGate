import type { ReactNode } from 'react';
import { Card, Skeleton } from 'antd';
import { CheckCheck, Coins, Layers3, Zap } from 'lucide-react';
import { compact, duration, money } from '../../api/format';
import type { Overview } from '../../api/types';

interface Props {
  summary?: Overview['summary'];
  loading: boolean;
  days: number;
}

export function Metrics({ summary, loading, days }: Props) {
  const items = [
    {
      title: '总花费',
      value: summary ? money(summary.totalCost) : '—',
      icon: <Coins size={19} />,
      note: 'USD · 按账单价格快照汇总',
    },
    {
      title: '请求总量',
      value: summary ? compact(summary.requests) : '—',
      icon: <Zap size={19} />,
      note: `最近 ${days} 天的已记录请求`,
    },
    {
      title: 'Token 用量',
      value: summary ? compact(summary.totalTokens) : '—',
      icon: <Layers3 size={19} />,
      note: summary
        ? `输入 ${compact(summary.promptTokens)} / 输出 ${compact(summary.completionTokens)}`
        : '输入与输出合计',
    },
    {
      title: '请求成功率',
      value: summary ? `${Number(summary.successRate).toFixed(1)}%` : '—',
      icon: <CheckCheck size={19} />,
      note: summary ? `平均首包 ${duration(summary.avgTtftMs)}` : '以完整响应为成功',
    },
  ];
  return (
    <div className="metric-grid">
      {items.map((item) => (
        <Metric key={item.title} {...item} loading={loading} />
      ))}
    </div>
  );
}

function Metric({
  title,
  value,
  icon,
  note,
  loading,
}: {
  title: string;
  value: string;
  icon: ReactNode;
  note: string;
  loading: boolean;
}) {
  return (
    <Card className="metric-card">
      <div className="metric-top">
        <span>{title}</span>
        <div className="metric-icon">{icon}</div>
      </div>
      {loading ? <Skeleton.Input active size="large" /> : <div className="metric-value">{value}</div>}
      <p>{note}</p>
    </Card>
  );
}
