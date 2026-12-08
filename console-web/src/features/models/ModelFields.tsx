import { Col, Form, Input, InputNumber, Row } from 'antd';

export function ModelFields() {
  return (
    <Row gutter={16}>
      <Col span={12}>
        <Form.Item label="对外模型别名" name="alias" rules={[{ required: true }, { max: 128 }]}>
          <Input placeholder="例如：my-chat-model" />
        </Form.Item>
      </Col>
      <Col span={12}>
        <Form.Item label="显示名称" name="displayName" rules={[{ required: true }, { max: 128 }]}>
          <Input placeholder="例如：通用对话模型" />
        </Form.Item>
      </Col>
      <Col span={12}>
        <Form.Item label="输入单价 · USD / 百万 Token" name="inputPrice" rules={[{ required: true }]}>
          <InputNumber stringMode min="0" max="100000" precision={6} className="full-width" />
        </Form.Item>
      </Col>
      <Col span={12}>
        <Form.Item label="输出单价 · USD / 百万 Token" name="outputPrice" rules={[{ required: true }]}>
          <InputNumber stringMode min="0" max="100000" precision={6} className="full-width" />
        </Form.Item>
      </Col>
    </Row>
  );
}
