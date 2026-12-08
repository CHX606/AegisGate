import { Checkbox, Col, Form, Input, InputNumber, Row, Switch } from 'antd';

export function ChannelFields() {
  return (
    <>
      <Form.Item label="渠道名称" name="name" rules={[{ required: true }, { max: 64 }]}>
        <Input placeholder="例如：OpenAI Production" />
      </Form.Item>
      <Form.Item
        label="上游服务地址"
        name="baseUrl"
        rules={[{ required: true }, { type: 'url', message: '请输入有效的 HTTP(S) 地址' }]}
        extra="可填服务根地址或以 /v1 结尾的地址。公网服务填写域名；Docker 连接 Windows/macOS 宿主机服务请用 http://host.docker.internal:端口，容器内 localhost 指向容器自身。"
      >
        <Input placeholder="https://api.openai.com" />
      </Form.Item>
      <Row gutter={20}>
        <Col span={12}>
          <Form.Item label="调度权重" name="weight" rules={[{ required: true }]}>
            <InputNumber min={1} max={100} precision={0} className="full-width" />
          </Form.Item>
        </Col>
        <Col span={12}>
          <Form.Item label="启用渠道" name="enabled" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Col>
      </Row>
    </>
  );
}

export function ChannelSecretField({ hasApiKey }: { hasApiKey: boolean }) {
  const extra = hasApiKey ? '已设置密钥；留空保留原值。' : '本地模拟渠道可留空。密钥保存后不会再次回显。';
  return (
    <>
      <Form.Item label="上游 API Key" name="apiKey" extra={extra}>
        <Input.Password
          autoComplete="new-password"
          placeholder={hasApiKey ? '留空保持现有密钥' : '输入供应商 API Key'}
        />
      </Form.Item>
      {hasApiKey && (
        <Form.Item name="clearApiKey" valuePropName="checked">
          <Checkbox>明确移除此渠道的现有密钥</Checkbox>
        </Form.Item>
      )}
    </>
  );
}
