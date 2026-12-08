import { afterEach, describe, expect, it, vi } from 'vitest';
import { api, ApiError, queryString, setCsrfToken } from './client';

afterEach(() => {
  vi.unstubAllGlobals();
  setCsrfToken('');
});

describe('admin API session boundaries', () => {
  it('uses same-origin cookies and CSRF on writes without exposing the admin token', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response('{"id":"1"}', { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);
    setCsrfToken('csrf-for-this-session');
    await api('/models', { method: 'POST', body: '{}' });
    const [url, options] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/admin/models');
    expect(options.credentials).toBe('same-origin');
    expect(options.headers.get('X-CSRF-Token')).toBe('csrf-for-this-session');
    expect(options.headers.has('X-Admin-Token')).toBe(false);
  });

  it('preserves errors and notifies the session owner when auth expires', async () => {
    const dispatchEvent = vi.fn();
    vi.stubGlobal('window', { dispatchEvent });
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('{"error":"Session expired"}', { status: 401 })));
    await expect(api('/models')).rejects.toEqual(new ApiError('Session expired', 401));
    expect(dispatchEvent).toHaveBeenCalledWith(expect.objectContaining({ type: 'session-expired' }));
  });

  it('encodes filters safely and omits missing fields', () => {
    expect(queryString({ model: 'alias/a & b', status: undefined, cursor: '', days: 7 })).toBe(
      'model=alias%2Fa+%26+b&days=7',
    );
  });

  it('accepts the empty 200 response used by session logout and delete endpoints', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 200 })));
    await expect(api('/session', { method: 'DELETE' })).resolves.toBeUndefined();
  });

  it.each(['/setup', '/register', '/session'])(
    'does not restart the session flow for public auth errors at %s',
    async (path) => {
      const dispatchEvent = vi.fn();
      vi.stubGlobal('window', { dispatchEvent });
      vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('{"error":"Unauthorized"}', { status: 401 })));
      await expect(api(path)).rejects.toEqual(new ApiError('Unauthorized', 401));
      expect(dispatchEvent).not.toHaveBeenCalled();
    },
  );
});
