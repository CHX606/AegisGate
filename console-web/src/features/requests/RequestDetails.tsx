import { Alert, Descriptions, Drawer, Typography } from 'antd';
import type { RequestLog } from '../../api/types';
import { count, dateTime, duration, money } from '../../api/format';
import { StatusTag } from '../../layout/StatusTag';

export function RequestDetails({ record, onClose }: { record: RequestLog | null; onClose: () => void }) {
  return (
    <Drawer title="请求详情" open={!!record} onClose={onClose} width={560}>
      {record && (
        <>
          <Typography.Paragraph copyable={{ text: record.requestId }} className="request-id">
            {record.requestId}
          </Typography.Paragraph>
          {['RECOVERED', 'INCOMPLETE'].includes(record.status) && (
            <Alert
              className="mb-24"
              type="warning"
              showIcon
              message="此调用可能按预扣量估算计费"
              description="恢复结算或缺失完整 usage 时，请结合上游用量进行对账。"
            />
          )}
          <Descriptions bordered column={1} size="small" items={details(record)} />
          <p className="form-hint">日志不保存请求提示词、响应正文或 API Key。</p>
        </>
      )}
    </Drawer>
  );
}

function details(record: RequestLog) {
  return [
    { key: 'status', label: '请求状态', children: <StatusTag status={record.status} /> },
    { key: 'time', label: '请求时间', children: dateTime(record.createdAt) },
    { key: 'tenant', label: '租户 ID', children: record.tenantId },
    { key: 'model', label: '对外模型别名', children: record.modelName },
    { key: 'upstream', label: '实际模型', children: record.upstreamModel || '—' },
    { key: 'channel', label: '上游渠道', children: record.upstreamNode || '—' },
    { key: 'http', label: 'HTTP 状态', children: record.httpStatus },
    { key: 'prompt', label: '输入 Token', children: count(record.promptTokens) },
    { key: 'completion', label: '输出 Token', children: count(record.completionTokens) },
    { key: 'cost', label: '费用', children: `${money(record.costAmount)} ${record.currency}` },
    { key: 'latency', label: '总耗时 / 首包', children: `${duration(record.latencyMs)} / ${duration(record.ttftMs)}` },
    { key: 'fallback', label: '故障切换', children: record.fallbackTriggered ? '已触发' : '未触发' },
    { key: 'error', label: '错误码', children: record.errorCode || '—' },
  ];
}
