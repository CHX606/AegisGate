import { describe, expect, it } from 'vitest';
import { credentialsPayload, passwordError, usernameError } from './credentials';

describe('administrator credentials', () => {
  it('trims the username while preserving its case and password spaces', () => {
    expect(credentialsPayload({ username: '  My.Admin_1  ', password: '  password123  ' })).toEqual({
      username: 'My.Admin_1',
      password: '  password123  ',
    });
  });

  it('accepts only the documented ASCII username alphabet and length', () => {
    expect(usernameError('ab')).not.toBe('');
    expect(usernameError('a'.repeat(33))).not.toBe('');
    expect(usernameError('管理员')).not.toBe('');
    expect(usernameError('a b')).not.toBe('');
    expect(usernameError('Admin_1.test-name')).toBe('');
  });

  it('enforces the BCrypt UTF-8 byte limit rather than character count', () => {
    expect(passwordError('a'.repeat(7))).not.toBe('');
    expect(passwordError('a'.repeat(8))).toBe('');
    expect(passwordError('a'.repeat(72))).toBe('');
    expect(passwordError('a'.repeat(73))).not.toBe('');
    expect(passwordError('中'.repeat(24))).toBe('');
    expect(passwordError('中'.repeat(25))).not.toBe('');
    expect(passwordError('🔐'.repeat(18))).toBe('');
    expect(passwordError('🔐'.repeat(19))).not.toBe('');
  });

  it('rejects all-whitespace passwords without stripping spaces from valid ones', () => {
    expect(passwordError('        ')).toBe('密码不能全部为空白');
    expect(passwordError('\t\t\t\t\t\t\t\t')).toBe('密码不能全部为空白');
    expect(credentialsPayload({ username: 'owner', password: '  abcdefgh  ' }).password).toBe('  abcdefgh  ');
  });
});
