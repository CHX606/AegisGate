import { useState } from 'react';
import { Alert, App, Button, Form } from 'antd';
import { UserRoundPlus } from 'lucide-react';
import { ApiError } from '../api/client';
import { useAuth } from './context';
import type { RegistrationCredentials } from './credentials';
import { registerAdmin } from './requests';
import { ConfirmPasswordField, PasswordField, UsernameField } from './CredentialFields';

export function RegistrationForm({ onRegistered }: { onRegistered: (username: string) => void }) {
  const state = useRegistration(onRegistered);
  return (
    <>
      <Alert
        type="info"
        showIcon
        message="仅创建首位管理员"
        description="注册成功后将永久关闭公开注册，请妥善保存账号与密码。"
        className="mb-24"
      />
      {state.error && <Alert type="error" showIcon message={state.error} className="mb-24" />}
      <Form form={state.form} layout="vertical" onFinish={state.register} requiredMark={false}>
        <UsernameField />
        <PasswordField registering />
        <ConfirmPasswordField />
        <Button type="primary" htmlType="submit" size="large" block loading={state.pending}>
          创建管理员 <UserRoundPlus size={17} />
        </Button>
      </Form>
    </>
  );
}

function useRegistration(onRegistered: (username: string) => void) {
  const auth = useAuth();
  const { message } = App.useApp();
  const [form] = Form.useForm<RegistrationCredentials>();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState('');
  const register = async (credentials: RegistrationCredentials) => {
    setPending(true);
    setError('');
    try {
      const result = await registerAdmin(credentials);
      form.resetFields();
      auth.completeRegistration();
      message.success('管理员已创建，请使用用户名和密码登录');
      onRegistered(result.username);
    } catch (failure) {
      setError((failure as Error).message);
      if (failure instanceof ApiError && failure.status === 403) {
        message.error(failure.message);
        await auth.refreshSetup();
      }
    } finally {
      setPending(false);
    }
  };
  return { form, pending, error, register };
}
