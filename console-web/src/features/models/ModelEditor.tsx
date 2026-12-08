import { useEffect } from 'react';
import { Form, Modal, Switch } from 'antd';
import type { Channel, ModelAlias } from '../../api/types';
import { ModelFields } from './ModelFields';
import { RouteFields } from './RouteFields';

export type ModelValues = Omit<ModelAlias, 'id'>;
interface Props {
  record: ModelAlias | null;
  open: boolean;
  channels: Channel[];
  pending: boolean;
  onClose: () => void;
  onSave: (values: ModelValues) => void;
}

export function ModelEditor({ record, open, channels, pending, onClose, onSave }: Props) {
  const [form] = Form.useForm<ModelValues>();
  useEffect(() => {
    if (open) {
      form.resetFields();
      form.setFieldsValue(record || { enabled: true, inputPrice: '0', outputPrice: '0', routes: [{}] });
    }
  }, [open, record, form]);
  const modal = {
    title: record ? '编辑模型别名' : '新增模型别名',
    open,
    onCancel: onClose,
    onOk: () => form.submit(),
    confirmLoading: pending,
    width: 720,
    okText: '保存模型',
    destroyOnHidden: true,
  };
  return (
    <Modal {...modal}>
      <Form form={form} layout="vertical" onFinish={onSave} requiredMark="optional">
        <ModelFields />
        <div className="form-section-title">
          上游路由 <span>同一别名可绑定多个渠道，按渠道权重分配。</span>
        </div>
        <RouteFields channels={channels} />
        <Form.Item name="enabled" label="启用模型" valuePropName="checked">
          <Switch />
        </Form.Item>
        <p className="form-hint">价格修改只影响之后的调用，历史账单保留原价格。配置通常在 5 秒内生效。</p>
      </Form>
    </Modal>
  );
}
