import { useEffect, useState } from 'react';
import { Segmented } from 'antd';
import { ShieldCheck } from 'lucide-react';
import { useAuth } from './context';
import { LoginForm } from './LoginForm';
import { RegistrationForm } from './RegistrationForm';
import { SetupStatus } from './SetupStatus';

export function LoginPage() {
  return (
    <div className="login-page">
      <LoginIntroduction />
      <LoginCard />
      <div className="login-copyright">AEGISGATE · YOUR MODELS, ONE GATEWAY.</div>
    </div>
  );
}

function LoginCard() {
  const auth = useAuth();
  const [view, setView] = useState('login');
  const [username, setUsername] = useState('');
  useEffect(() => {
    setView(auth.registrationOpen ? 'register' : 'login');
  }, [auth.registrationOpen]);
  const registering = auth.registrationOpen === true && view === 'register';
  const registered = (value: string) => {
    setUsername(value);
    setView('login');
  };
  return (
    <section className="login-card">
      <div className="eyebrow">{registering ? 'INITIAL SETUP' : 'WELCOME BACK'}</div>
      <h2>{registering ? '创建首位管理员' : '登录管理后台'}</h2>
      <p className="muted">{registering ? '完成首次初始化，开始管理模型网关。' : '连接你的模型、流量与花费。'}</p>
      <SetupStatus />
      {auth.registrationOpen === true && (
        <Segmented
          className="auth-tabs"
          block
          value={view}
          onChange={setView}
          options={[
            { label: '账号登录', value: 'login' },
            { label: '首次注册', value: 'register' },
          ]}
        />
      )}
      {registering ? <RegistrationForm onRegistered={registered} /> : <LoginForm initialUsername={username} />}
      <p className="login-note">登录信息通过 HttpOnly 会话保存，密码不会保存到浏览器本地存储。</p>
    </section>
  );
}

function LoginIntroduction() {
  return (
    <section className="login-intro">
      <div className="login-brand">
        <ShieldCheck size={35} />
        <span>AegisGate</span>
      </div>
      <div className="eyebrow">AI INFRASTRUCTURE, UNDER CONTROL</div>
      <h1>
        让每一次调用，
        <br />
        清晰可见。
      </h1>
      <p>
        统一模型入口，掌握实时用量，
        <br />
        让成本与稳定性尽在掌握。
      </p>
      <div className="login-pills">
        <span>模型路由</span>
        <span>花费统计</span>
        <span>流式网关</span>
      </div>
      <div className="login-art">
        <div />
        <div />
        <div />
        <ShieldCheck size={78} strokeWidth={1.2} />
      </div>
    </section>
  );
}
