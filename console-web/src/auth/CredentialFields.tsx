import { Form, Input } from 'antd';
import { KeyRound, UserRound } from 'lucide-react';
import { passwordError, usernameError } from './credentials';

const usernameRules = [
  {
    validator: async (_: unknown, value = '') => {
      const error = usernameError(value);
      if (error) throw new Error(error);
    },
  },
];
const passwordRules = [
  {
    validator: async (_: unknown, value = '') => {
      const error = passwordError(value);
      if (error) throw new Error(error);
    },
  },
];

export function UsernameField() {
  return (
    <Form.Item
      label="用户名"
      name="username"
      rules={usernameRules}
      extra="3–32 位英文字母、数字、_、. 或 -；保留输入大小写，登录不区分大小写，忽略首尾空格。"
    >
      <Input
        size="large"
        prefix={<UserRound size={17} />}
        placeholder="输入管理员用户名"
        autoComplete="username"
        autoCapitalize="none"
        spellCheck={false}
      />
    </Form.Item>
  );
}

export function PasswordField({ registering = false }: { registering?: boolean }) {
  const extra = registering ? '8–72 个 UTF-8 字节；中文与 emoji 占多个字节，首尾空格属于密码。' : undefined;
  return (
    <Form.Item label="密码" name="password" rules={passwordRules} extra={extra}>
      <Input.Password
        size="large"
        prefix={<KeyRound size={17} />}
        placeholder={registering ? '设置管理员密码' : '输入密码'}
        autoComplete={registering ? 'new-password' : 'current-password'}
      />
    </Form.Item>
  );
}

export function ConfirmPasswordField() {
  return (
    <Form.Item
      label="确认密码"
      name="confirmPassword"
      dependencies={['password']}
      rules={[
        ({ getFieldValue }) => ({
          validator: async (_, value) => {
            if (!value || value !== getFieldValue('password')) throw new Error('两次输入的密码不一致');
          },
        }),
      ]}
    >
      <Input.Password
        size="large"
        prefix={<KeyRound size={17} />}
        placeholder="再次输入密码"
        autoComplete="new-password"
      />
    </Form.Item>
  );
}
