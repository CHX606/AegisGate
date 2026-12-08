import { useCallback, useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { api, setCsrfToken } from '../api/client';
import type { Session } from '../api/types';
import type { Credentials } from './credentials';
import { loginAdmin, restoreSession } from './requests';

export function useAdminSession() {
  const [loading, setLoading] = useState(true);
  const [session, setSession] = useState<Session | null>(null);
  const [error, setError] = useState('');
  const queries = useQueryClient();
  const apply = useCallback((value: Session | null) => {
    setSession(value);
    setCsrfToken(value?.csrfToken || '');
  }, []);
  useSessionRestore(apply, setLoading, setError);
  const login = async (credentials: Credentials) => {
    apply(await loginAdmin(credentials));
    setError('');
  };
  const logout = async () => {
    await api('/session', { method: 'DELETE' });
    apply(null);
    queries.clear();
  };
  return { loading, authenticated: !!session?.authenticated, username: session?.username || '', error, login, logout };
}

function useSessionRestore(
  apply: (session: Session | null) => void,
  loading: (value: boolean) => void,
  error: (value: string) => void,
) {
  const queries = useQueryClient();
  useEffect(() => {
    let active = true;
    const expire = () => {
      apply(null);
      queries.clear();
    };
    window.addEventListener('session-expired', expire);
    restoreSession()
      .then((session) => {
        if (active) apply(session);
      })
      .catch((failure: Error) => {
        if (active) error(failure.message);
      })
      .finally(() => {
        if (active) loading(false);
      });
    return () => {
      active = false;
      window.removeEventListener('session-expired', expire);
    };
  }, [apply, loading, error, queries]);
}
