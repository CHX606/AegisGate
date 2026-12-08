import { Button, Card, Form, Space } from 'antd';
import type { FormInstance } from 'antd';
import { Send, Square } from 'lucide-react';
import type { ModelAlias } from '../../api/types';
import type { CompletionInput } from './completion';
import { ConnectionFields, PromptFields } from './CompletionFields';

interface Props {
  form: FormInstance<CompletionInput>;
  models: ModelAlias[];
  loading: boolean;
  pending: boolean;
  onSend: (input: CompletionInput) => void;
  onStop: () => void;
}
const initialValues = {
  apiKey: 'ag-demo-key',
  prompt: '你好，请简短介绍你能帮助我做什么。',
  maxTokens: 64,
  stream: true,
};

export function RequestPanel({ form, models, loading, pending, onSend, onStop }: Props) {
  return (
    <Card title="请求配置" className="request-panel">
      <Form
        form={form}
        layout="vertical"
        initialValues={initialValues}
        onFinish={onSend}
        requiredMark="optional"
        disabled={pending}
      >
        <ConnectionFields models={models} loading={loading} />
        <PromptFields />
        <Button
          type="primary"
          htmlType="submit"
          block
          icon={<Send size={16} />}
          loading={pending}
          disabled={!models.length}
        >
          发送请求
        </Button>
      </Form>
      {pending && (
        <Button className="stop-button" danger block icon={<Square size={14} />} onClick={onStop}>
          停止生成
        </Button>
      )}
      <Space className="form-hint">请求会消耗所选租户的实际配额。</Space>
    </Card>
  );
}
