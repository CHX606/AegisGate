import { Empty, Skeleton } from 'antd';
import {
  Area,
  AreaChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import type { DailyUsage, UsageGroup } from '../../api/types';
import { count, money } from '../../api/format';

const colors = ['#315bff', '#7c8cff', '#40c8c1', '#ffb85c', '#bb89ed', '#aec6dc'];
const axisTick = { fontSize: 11, fill: '#8a96aa' };
const axisMoney = (value: number) => `$${value < 0.01 ? value.toFixed(5) : value.toFixed(2)}`;

export function SpendChart({ rows, loading }: { rows: DailyUsage[]; loading: boolean }) {
  if (loading) return <Skeleton active paragraph={{ rows: 6 }} />;
  if (!rows.length || !rows.some((row) => row.requests > 0))
    return <Empty className="chart-empty" description="还没有调用记录，发起一次模型调用后查看趋势" />;
  const data = rows.map((row) => ({ ...row, cost: Number(row.totalCost), day: row.date.slice(5) }));
  return (
    <div className="spend-chart">
      <ResponsiveContainer width="100%" height={270}>
        <AreaChart data={data} margin={{ top: 18, left: 0, right: 12, bottom: 0 }}>
          <defs>
            <linearGradient id="spendFill" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="#315bff" stopOpacity={0.18} />
              <stop offset="100%" stopColor="#315bff" stopOpacity={0.01} />
            </linearGradient>
          </defs>
          <CartesianGrid strokeDasharray="4 5" vertical={false} stroke="#edf0f6" />
          <XAxis dataKey="day" tickLine={false} axisLine={false} tick={axisTick} dy={10} />
          <YAxis tickLine={false} axisLine={false} tick={axisTick} width={65} tickFormatter={axisMoney} />
          <Tooltip
            formatter={(value) => [money(Number(value)), '花费']}
            contentStyle={{ border: '1px solid #e5eaf2', borderRadius: 10 }}
          />
          <Area
            type="monotone"
            dataKey="cost"
            stroke="#315bff"
            strokeWidth={2.5}
            fill="url(#spendFill)"
            activeDot={{ r: 5 }}
          />
        </AreaChart>
      </ResponsiveContainer>
    </div>
  );
}

export function ModelDistribution({ rows, loading }: { rows: UsageGroup[]; loading: boolean }) {
  if (loading) return <Skeleton active paragraph={{ rows: 6 }} />;
  if (!rows.length) return <Empty className="chart-empty" description="还没有模型消费" />;
  const data = distributionData(rows);
  return (
    <>
      <div className="distribution-chart">
        <ResponsiveContainer width="100%" height={174}>
          <PieChart>
            <Pie
              data={data}
              dataKey="cost"
              nameKey="name"
              innerRadius={53}
              outerRadius={76}
              paddingAngle={3}
              stroke="none"
            >
              {data.map((row, index) => (
                <Cell key={row.name} fill={colors[index]} />
              ))}
            </Pie>
            <Tooltip formatter={(value) => money(Number(value))} />
          </PieChart>
        </ResponsiveContainer>
        <div className="donut-label">
          <span>使用模型</span>
          <strong>{count(rows.length)}</strong>
        </div>
      </div>
      <DistributionLegend data={data} />
    </>
  );
}

function DistributionLegend({ data }: { data: ReturnType<typeof distributionData> }) {
  return (
    <div className="chart-legend">
      {data.map((row, index) => (
        <div key={row.name}>
          <i style={{ background: colors[index] }} />
          <span title={row.name}>{row.name}</span>
          <strong>{money(row.cost)}</strong>
        </div>
      ))}
    </div>
  );
}

function distributionData(rows: UsageGroup[]) {
  const data = rows.slice(0, 5).map((row) => ({ ...row, cost: Number(row.totalCost) }));
  const other = rows.slice(5).reduce((sum, row) => sum + Number(row.totalCost), 0);
  if (other > 0) data.push({ name: '其他模型', cost: other, totalCost: String(other), requests: 0, totalTokens: 0 });
  return data;
}
