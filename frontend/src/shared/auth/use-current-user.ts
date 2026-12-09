import { useProfile } from '@/shared/api/generated/endpoints/me/me';
import { useAuthStore } from './auth-store';

/**
 * The session status and, once signed in, the profile from `GET /me` (name, e-mail,
 * `emailVerified`, roles and permissions). The profile is not fetched for guests.
 */
export function useCurrentUser() {
  const status = useAuthStore((state) => state.status);
  const authenticated = status === 'authenticated';
  const query = useProfile({ query: { enabled: authenticated } });

  return {
    status,
    profile: authenticated ? query.data : undefined,
    profileError: authenticated ? query.error : null,
    isProfileLoading: authenticated && query.isPending,
  };
}
