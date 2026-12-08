import { useEffect } from 'react';
import { Form, Input, InputNumber, Modal, Switch } from 'antd';
import type { Tenant } from '../../api/types';

export interface TenantValues {
  name: string;
  enabled: boolean;
  tokenBalance?: number;
  qpsLimit: number;
}
interface Props {
  record: Tenant | null;
  open: boolean;
  pending: boolean;
  onClose: () => void;
  onSave: (values: TenantValues) => void;
}

export function TenantEditor({ record, open, pending, onClose, onSave }: Props) {
  const [form] = Form.useForm<TenantValues>();
  useEffect(() => {
    if (open) {
      form.resetFields();
      form.setFieldsValue(record || { enabled: true, tokenBalance: 1000000, qpsLimit: 100 });
    }
  }, [open, record, form]);
  const modal = {
    title: record ? '编辑租户' : '创建租户与 API Key',
    open,
    onCancel: onClose,
    onOk: () => form.submit(),
    confirmLoading: pending,
    okText: record ? '保存' : '创建并生成密钥',
    destroyOnHidden: true,
  };
  return (
    <Modal {...modal}>
      <Form form={form} layout="vertical" onFinish={onSave} requiredMark="optional">
        <TenantFields editing={!!record} />
        <p className="form-hint">新密钥只显示一次。停用或轮换后，旧授权会在短暂缓存窗口内失效。</p>
      </Form>
    </Modal>
  );
}

function TenantFields({ editing }: { editing: boolean }) {
  return (
    <>
      <Form.Item label="租户名称" name="name" rules={[{ required: true }, { max: 128 }]}>
        <Input placeholder="例如：内容助手应用" />
      </Form.Item>
      {!editing && (
        <Form.Item
          label="初始 Token 配额"
          name="tokenBalance"
          rules={[{ required: true }]}
          extra="创建后按调用用量扣减，本页面不直接修改已运行账户余额。"
        >
          <InputNumber min={0} max={1000000000000} precision={0} className="full-width" />
        </Form.Item>
      )}
      <Form.Item label="每秒请求上限" name="qpsLimit" rules={[{ required: true }]}>
        <InputNumber min={1} max={100000} precision={0} className="full-width" />
      </Form.Item>
      {editing && (
        <Form.Item label="启用租户" name="enabled" valuePropName="checked">
          <Switch />
        </Form.Item>
      )}
    </>
  );
}
