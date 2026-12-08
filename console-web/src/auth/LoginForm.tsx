import { useEffect, useState } from 'react';
import { Alert, Button, Form } from 'antd';
import { ArrowRight } from 'lucide-react';
import { useAuth } from './context';
import type { Credentials } from './credentials';
import { PasswordField, UsernameField } from './CredentialFields';

export function LoginForm({ initialUsername }: { initialUsername: string }) {
  const auth = useAuth();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState(auth.error);
  const [form] = Form.useForm<Credentials>();
  useEffect(() => {
    form.setFieldsValue({ username: initialUsername, password: '' });
  }, [form, initialUsername]);
  const login = async (credentials: Credentials) => {
    setPending(true);
    setError('');
    try {
      await auth.login(credentials);
    } catch (failure) {
      setError((failure as Error).message);
    } finally {
      setPending(false);
    }
  };
  return (
    <>
      {error && <Alert type="error" showIcon message={error} className="mb-24" />}
      <Form form={form} layout="vertical" onFinish={login} requiredMark={false}>
        <UsernameField />
        <PasswordField />
        <Button type="primary" htmlType="submit" size="large" block loading={pending}>
          进入控制台 <ArrowRight size={17} />
        </Button>
      </Form>
    </>
  );
}
