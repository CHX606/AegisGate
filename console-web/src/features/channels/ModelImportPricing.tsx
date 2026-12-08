import { Alert, Col, Form, InputNumber, Row, Space, Button } from 'antd';
import { Link } from 'react-router-dom';
import type { ModelImportResult } from './modelDiscovery';

export function ModelImportPricing() {
  return (
    <>
      <Alert
        className="mb-24"
        showIcon
        type="warning"
        message="上游模型列表不提供报价，请自行填写价格"
        description="默认单价为 0，表示免费计费。以下价格将统一应用于选中的模型，之后可逐个编辑。同名别名会跳过，不覆盖已有配置。"
      />
      <Row gutter={16}>
        <Col span={12}>
          <Form.Item
            label="输入单价 · USD / 百万 Token"
            name="inputPrice"
            rules={[{ required: true, message: '请填写输入单价' }]}
          >
            <InputNumber stringMode min="0" max="100000" precision={6} className="full-width" />
          </Form.Item>
        </Col>
        <Col span={12}>
          <Form.Item
            label="输出单价 · USD / 百万 Token"
            name="outputPrice"
            rules={[{ required: true, message: '请填写输出单价' }]}
          >
            <InputNumber stringMode min="0" max="100000" precision={6} className="full-width" />
          </Form.Item>
        </Col>
      </Row>
    </>
  );
}

export function ModelImportSuccess({ result, close }: { result?: ModelImportResult; close: () => void }) {
  if (!result) return null;
  return (
    <Alert
      className="mb-24"
      type="success"
      showIcon
      message={`创建 ${result.importedCount} 个模型，跳过 ${result.skippedCount} 个同名别名`}
      description={
        <Space wrap>
          <span>已有配置未被覆盖，新增路由通常在 5 秒内生效。</span>
          <Link to="/models" onClick={close}>
            <Button type="link" size="small">
              查看模型
            </Button>
          </Link>
          <Link to="/playground" onClick={close}>
            <Button type="link" size="small">
              前往体验
            </Button>
          </Link>
        </Space>
      }
    />
  );
}
