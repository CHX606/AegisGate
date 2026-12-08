import { afterEach, describe, expect, it, vi } from 'vitest';
import { loginAdmin, readSetup, registerAdmin, restoreSession } from './requests';

afterEach(() => vi.unstubAllGlobals());

describe('single administrator registration flow', () => {
  it('registers without logging in or sending the confirmation field', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(new Response('{"registered":true,"username":"Owner"}', { status: 201 }));
    vi.stubGlobal('fetch', fetchMock);
    await expect(
      registerAdmin({ username: ' Owner ', password: '  pass12345 ', confirmPassword: '  pass12345 ' }),
    ).resolves.toEqual({ registered: true, username: 'Owner' });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/admin/register');
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ username: 'Owner', password: '  pass12345 ' });
  });

  it('rejects mismatching confirmation before making a request', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    await expect(
      registerAdmin({ username: 'owner', password: 'password123', confirmPassword: 'different123' }),
    ).rejects.toThrow('不一致');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('does not interpret setup failures or malformed responses as permission to register', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(new Response('{"error":"Database unavailable"}', { status: 503 }))
        .mockResolvedValueOnce(new Response('{}', { status: 200 })),
    );
    await expect(readSetup()).rejects.toThrow('Database unavailable');
    await expect(readSetup()).rejects.toThrow('初始化状态');
  });

  it('accepts both explicit setup states', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(new Response('{"registrationOpen":true}'))
        .mockResolvedValueOnce(new Response('{"registrationOpen":false}')),
    );
    await expect(readSetup()).resolves.toEqual({ registrationOpen: true });
    await expect(readSetup()).resolves.toEqual({ registrationOpen: false });
  });

  it('logs in with credentials and receives the username and CSRF token', async () => {
    const session = { authenticated: true, csrfToken: 'csrf-test', username: 'Owner' };
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(session)));
    vi.stubGlobal('fetch', fetchMock);
    await expect(loginAdmin({ username: ' OWNER ', password: 'password123' })).resolves.toEqual(session);
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ username: 'OWNER', password: 'password123' });
  });

  it('treats anonymous session restore as unauthenticated and propagates server failure', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(new Response('{"error":"Unauthorized"}', { status: 401 }))
        .mockResolvedValueOnce(new Response('{"error":"Unavailable"}', { status: 503 })),
    );
    await expect(restoreSession()).resolves.toBeNull();
    await expect(restoreSession()).rejects.toThrow('Unavailable');
  });
});
