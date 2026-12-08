import { Form, Input, InputNumber, Select, Switch } from 'antd';
import type { ModelAlias } from '../../api/types';

export function ConnectionFields({ models, loading }: { models: ModelAlias[]; loading: boolean }) {
  const options = models.map((row) => ({ value: row.alias, label: `${row.displayName} · ${row.alias}` }));
  return (
    <>
      <Form.Item label="调用模型" name="model" rules={[{ required: true, message: '请选择模型' }]}>
        <Select placeholder="选择已启用的模型" loading={loading} options={options} />
      </Form.Item>
      <Form.Item
        label="租户 API Key"
        name="apiKey"
        rules={[{ required: true }]}
        extra="仅保留在当前页面内存。默认值是公开的本地演示密钥。"
      >
        <Input.Password autoComplete="off" />
      </Form.Item>
    </>
  );
}

export function PromptFields() {
  return (
    <>
      <Form.Item
        label="消息"
        name="prompt"
        rules={[{ required: true }, { max: 16000, message: '消息过长，请缩短后发送' }]}
      >
        <Input.TextArea rows={6} placeholder="输入要发给模型的消息…" />
      </Form.Item>
      <div className="playground-options">
        <Form.Item label="最大输出 Token" name="maxTokens" rules={[{ required: true }]}>
          <InputNumber min={1} max={4096} precision={0} />
        </Form.Item>
        <Form.Item label="流式输出" name="stream" valuePropName="checked">
          <Switch />
        </Form.Item>
      </div>
    </>
  );
}
