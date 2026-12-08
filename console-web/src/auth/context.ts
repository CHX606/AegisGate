import { createContext, useContext } from 'react';
import type { Credentials } from './credentials';

export interface AuthState {
  loading: boolean;
  authenticated: boolean;
  username: string;
  error: string;
  registrationOpen: boolean | null;
  setupLoading: boolean;
  setupError: string;
  refreshSetup: () => Promise<void>;
  completeRegistration: () => void;
  login: (credentials: Credentials) => Promise<void>;
  logout: () => Promise<void>;
}
export const AuthContext = createContext<AuthState | null>(null);
export function useAuth() {
  const state = useContext(AuthContext);
  if (!state) throw new Error('Authentication provider is missing');
  return state;
}
