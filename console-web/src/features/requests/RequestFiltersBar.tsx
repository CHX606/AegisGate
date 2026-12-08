import { Button, Select, Space } from 'antd';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import type { ModelAlias, Tenant } from '../../api/types';
import type { RequestFilters } from './useRequestLogs';

const statuses = [
  { value: 'SUCCESS', label: '成功' },
  { value: 'FAILED', label: '失败' },
  { value: 'CANCELLED', label: '已取消' },
  { value: 'INCOMPLETE', label: '未完整返回' },
  { value: 'RECOVERED', label: '恢复估算' },
];
const periods = [
  { value: 7, label: '近 7 天' },
  { value: 30, label: '近 30 天' },
  { value: 90, label: '近 90 天' },
];
interface Props {
  filters: RequestFilters;
  change: (value: Partial<RequestFilters>) => void;
  models?: ModelAlias[];
  tenants?: Tenant[];
}

export function RequestFiltersBar({ filters, change, models, tenants }: Props) {
  const modelSelect = {
    allowClear: true,
    showSearch: true,
    optionFilterProp: 'label',
    placeholder: '所有模型',
    value: filters.model,
    onChange: (model: string | undefined) => change({ model }),
    options: models?.map((row) => ({ label: row.alias, value: row.alias })),
  };
  const tenantSelect = {
    allowClear: true,
    showSearch: true,
    optionFilterProp: 'label',
    placeholder: '所有租户',
    value: filters.tenantId,
    onChange: (tenantId: string | undefined) => change({ tenantId }),
    options: tenants?.map((row) => ({ label: row.name, value: row.id })),
  };
  return (
    <div className="filter-bar">
      <Select value={filters.days} onChange={(days) => change({ days })} options={periods} />
      <Select {...modelSelect} />
      <Select
        allowClear
        placeholder="所有状态"
        value={filters.status}
        onChange={(status) => change({ status })}
        options={statuses}
      />
      <Select {...tenantSelect} />
    </div>
  );
}

interface PagingProps {
  cursors: string[];
  nextCursor?: string | null;
  loading: boolean;
  change: (value: string[]) => void;
}

export function RequestPaging({ cursors, nextCursor, loading, change }: PagingProps) {
  return (
    <div className="cursor-pagination">
      <span className="muted">第 {cursors.length} 页 · 每页 20 条 · CSV 最多导出 10,000 条</span>
      <Space>
        <Button
          icon={<ChevronLeft size={15} />}
          disabled={cursors.length === 1 || loading}
          onClick={() => change(cursors.slice(0, -1))}
        >
          上一页
        </Button>
        <Button disabled={!nextCursor || loading} onClick={() => change([...cursors, nextCursor!])}>
          下一页 <ChevronRight size={15} />
        </Button>
      </Space>
    </div>
  );
}
