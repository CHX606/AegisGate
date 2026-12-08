import { Alert, Button, Card, Empty, Space, Spin, Tag, Typography } from 'antd';
import { Bot, CheckCheck, Copy, Radio } from 'lucide-react';
import { count, duration } from '../../api/format';
import type { CompletionResult } from './completion';

interface Props {
  text: string;
  pending: boolean;
  error: string;
  result?: CompletionResult;
  onCopy: () => void;
}

export function ResponsePanel({ text, pending, error, result, onCopy }: Props) {
  const title = (
    <Space>
      <Bot size={18} />
      模型响应
    </Space>
  );
  const copy = (
    <Button type="text" icon={<Copy size={16} />} disabled={!text} onClick={onCopy}>
      复制
    </Button>
  );
  return (
    <Card className="response-panel" title={title} extra={copy}>
      {error && <Alert className="mb-24" type="warning" showIcon message={error} />}
      {!text && !pending && !error && <ResponseEmpty />}
      {pending && !text && (
        <div className="waiting-response">
          <Spin />
          <span>正在等待模型响应…</span>
        </div>
      )}
      {text && <div className={`response-text ${pending ? 'generating' : ''}`}>{text}</div>}
      {result && <ResponseMeta result={result} />}
    </Card>
  );
}

function ResponseEmpty() {
  return (
    <div className="playground-empty">
      <div>
        <Bot size={35} strokeWidth={1.3} />
      </div>
      <Empty image={null} description="配置模型并发送消息，响应将在这里显示。" />
    </div>
  );
}

function ResponseMeta({ result }: { result: CompletionResult }) {
  return (
    <div className="response-meta">
      <Space wrap>
        <Tag icon={<CheckCheck size={12} />} color="success">
          响应完成
        </Tag>
        <Tag>{duration(result.elapsedMs)}</Tag>
        {result.ttftMs > 0 && <Tag>首包 {duration(result.ttftMs)}</Tag>}
        {result.upstream && <Tag icon={<Radio size={12} />}>{result.upstream}</Tag>}
        {result.fallback && <Tag color="blue">已故障切换</Tag>}
      </Space>
      {result.usage && (
        <p>
          输入 {count(result.usage.prompt_tokens)} / 输出 {count(result.usage.completion_tokens)} / 合计{' '}
          {count(result.usage.total_tokens)} Token
        </p>
      )}
      {result.requestId && (
        <Typography.Paragraph copyable={{ text: result.requestId }} className="muted">
          请求 ID · {result.requestId}
        </Typography.Paragraph>
      )}
      <span className="muted">账单异步入库，可在请求日志查看最终费用。</span>
    </div>
  );
}
