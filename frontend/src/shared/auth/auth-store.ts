import { create } from 'zustand';

/** `unknown` until the first refresh at start-up has answered. */
export type AuthStatus = 'unknown' | 'authenticated' | 'anonymous';

type AuthState = {
  /** The access token. Kept in memory only: never persisted, never logged. */
  accessToken: string | null;
  status: AuthStatus;
  /** The last sign-out ended the session here but did not reach the server; offer a retry. */
  signOutFailed: boolean;
  setToken: (accessToken: string) => void;
  clear: () => void;
  setSignOutFailed: (failed: boolean) => void;
};

/**
 * Who is signed in. Plain setters only: signing in or out, and telling the other tabs, goes through
 * src/shared/auth/session.ts.
 */
export const useAuthStore = create<AuthState>()((set) => ({
  accessToken: null,
  status: 'unknown',
  signOutFailed: false,
  setToken: (accessToken) => set({ accessToken, status: 'authenticated', signOutFailed: false }),
  clear: () => set({ accessToken: null, status: 'anonymous' }),
  setSignOutFailed: (signOutFailed) => set({ signOutFailed }),
}));
