import { api, ApiError, save } from '../api/client';
import type { Session } from '../api/types';
import { credentialsPayload, type Credentials, type RegistrationCredentials } from './credentials';

export interface Setup {
  registrationOpen: boolean;
}
export interface Registration {
  registered: true;
  username: string;
}

export async function readSetup(): Promise<Setup> {
  const setup = await api<Setup>('/setup');
  if (typeof setup?.registrationOpen !== 'boolean') throw new Error('无法确认管理员初始化状态，请重试');
  return setup;
}

export async function restoreSession(): Promise<Session | null> {
  try {
    return await api<Session>('/session');
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null;
    throw error;
  }
}

export function loginAdmin(credentials: Credentials) {
  return save<Session>('/session', credentialsPayload(credentials));
}

export async function registerAdmin(credentials: RegistrationCredentials): Promise<Registration> {
  if (credentials.password !== credentials.confirmPassword) throw new Error('两次输入的密码不一致');
  const result = await save<Registration>('/register', credentialsPayload(credentials));
  if (!result?.registered || !result.username) throw new Error('注册响应异常，请检查管理员初始化状态');
  return result;
}
