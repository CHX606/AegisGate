export interface Credentials {
  username: string;
  password: string;
}
export interface RegistrationCredentials extends Credentials {
  confirmPassword: string;
}

export function normalizeUsername(value: string) {
  return value.trim();
}

export function usernameError(value: string) {
  return /^[A-Za-z0-9_.-]{3,32}$/.test(normalizeUsername(value))
    ? ''
    : '用户名须为 3–32 位英文字母、数字、下划线、点或短横线';
}

export function passwordError(value: string) {
  if (!value.trim()) return '密码不能全部为空白';
  const bytes = new TextEncoder().encode(value).length;
  return bytes >= 8 && bytes <= 72 ? '' : '密码须为 8–72 个 UTF-8 字节，中文与 emoji 会占多个字节';
}

export function credentialsPayload(value: Credentials): Credentials {
  const error = usernameError(value.username) || passwordError(value.password);
  if (error) throw new Error(error);
  return { username: normalizeUsername(value.username), password: value.password };
}
