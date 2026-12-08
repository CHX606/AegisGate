import { Tag } from 'antd';

const statuses: Record<string, [string, string]> = {
  SUCCESS: ['success', '成功'],
  FAILED: ['error', '失败'],
  CANCELLED: ['default', '已取消'],
  INCOMPLETE: ['warning', '未完整返回'],
  RECOVERED: ['orange', '恢复估算'],
  UNPAID: ['warning', '待支付'],
  PAID: ['success', '已支付'],
  CLOSED: ['default', '已关闭'],
};

export function StatusTag({ status }: { status: string }) {
  const [color, label] = statuses[status] || ['default', status];
  return (
    <Tag color={color} bordered={false}>
      {label}
    </Tag>
  );
}
