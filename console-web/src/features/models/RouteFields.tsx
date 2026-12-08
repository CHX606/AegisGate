import { Button, Form, Input, Select, Space } from 'antd';
import type { FormListFieldData } from 'antd';
import { MinusCircle, Plus } from 'lucide-react';
import type { Channel } from '../../api/types';

const routeRules = [
  {
    validator: async (_: unknown, value: unknown[]) => {
      if (!value?.length) throw new Error('至少配置一条上游路由');
    },
  },
];

export function RouteFields({ channels }: { channels: Channel[] }) {
  return (
    <Form.List name="routes" rules={routeRules}>
      {(fields, { add, remove }, { errors }) => (
        <>
          <Space direction="vertical" className="full-width" size={0}>
            {fields.map((field) => (
              <RouteRow key={field.key} field={field} channels={channels} remove={remove} />
            ))}
          </Space>
          <Form.ErrorList errors={errors} />
          <Button
            className="mb-24"
            type="dashed"
            block
            icon={<Plus size={15} />}
            disabled={fields.length >= 16}
            onClick={() => add()}
          >
            添加上游路由
          </Button>
        </>
      )}
    </Form.List>
  );
}

function RouteRow({
  field,
  channels,
  remove,
}: {
  field: FormListFieldData;
  channels: Channel[];
  remove: (index: number) => void;
}) {
  const options = channels.map((channel) => ({
    value: channel.id,
    label: `${channel.name}${channel.enabled ? '' : '（已停用）'}`,
  }));
  return (
    <div className="route-row">
      <Form.Item name={[field.name, 'channelId']} rules={[{ required: true, message: '选择渠道' }]}>
        <Select placeholder="选择上游渠道" options={options} />
      </Form.Item>
      <Form.Item
        name={[field.name, 'upstreamModel']}
        rules={[{ required: true, message: '填写上游模型名' }, { max: 128 }]}
      >
        <Input placeholder="供应商实际模型名称" />
      </Form.Item>
      <Button
        type="text"
        danger
        icon={<MinusCircle size={17} />}
        onClick={() => remove(field.name)}
        aria-label="移除路由"
      />
    </div>
  );
}
