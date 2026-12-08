import type { ReactNode } from 'react';
import { AuthContext } from './context';
import { useAdminSession } from './useAdminSession';
import { useAdminSetup } from './useAdminSetup';

export function AuthProvider({ children }: { children: ReactNode }) {
  const session = useAdminSession();
  const setup = useAdminSetup();
  return <AuthContext.Provider value={{ ...session, ...setup }}>{children}</AuthContext.Provider>;
}
