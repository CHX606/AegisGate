import { useEffect } from 'react';
import { Form, Modal } from 'antd';
import type { Channel } from '../../api/types';
import { ChannelFields, ChannelSecretField } from './ChannelFields';

export interface ChannelValues {
  name: string;
  baseUrl: string;
  apiKey?: string;
  clearApiKey?: boolean;
  weight: number;
  enabled: boolean;
}
interface Props {
  record: Channel | null;
  open: boolean;
  pending: boolean;
  onClose: () => void;
  onSave: (values: ChannelValues) => void;
}

export function ChannelEditor({ record, open, pending, onClose, onSave }: Props) {
  const [form] = Form.useForm<ChannelValues>();
  useEffect(() => {
    if (open) {
      form.resetFields();
      form.setFieldsValue(record ? { ...record, apiKey: '', clearApiKey: false } : { weight: 1, enabled: true });
    }
  }, [open, record, form]);
  const modal = {
    title: record ? '编辑上游渠道' : '新增上游渠道',
    open,
    onCancel: onClose,
    onOk: () => form.submit(),
    confirmLoading: pending,
    okText: '保存渠道',
    width: 600,
    destroyOnHidden: true,
  };
  return (
    <Modal {...modal}>
      <Form form={form} layout="vertical" onFinish={onSave} requiredMark="optional">
        <ChannelFields />
        <ChannelSecretField hasApiKey={!!record?.hasApiKey} />
        <p className="form-hint">
          先保存渠道，再在列表点击“获取模型”，勾选导入即可创建模型别名与路由；也可在模型页手动配置。停用渠道会影响其所有模型路由。
        </p>
      </Form>
    </Modal>
  );
}
