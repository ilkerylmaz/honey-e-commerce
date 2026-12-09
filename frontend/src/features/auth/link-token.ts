import { useEffect, useState } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router';

function tokenFromState(state: unknown): string | null {
  if (typeof state === 'object' && state !== null) {
    const token = (state as Record<string, unknown>).token;
    return typeof token === 'string' ? token : null;
  }
  return null;
}

/**
 * The `?token=` of an e-mail link (verification, password reset). The token is removed from the
 * address bar at once, so it does not stay in the history, a bookmark or a screenshot; it moves to
 * the history entry's state, so a remount of the page still has it.
 */
export function useLinkToken(): string | null {
  const [searchParams] = useSearchParams();
  const location = useLocation();
  const navigate = useNavigate();
  const fromUrl = searchParams.get('token');
  const [token] = useState(() => fromUrl ?? tokenFromState(location.state));

  useEffect(() => {
    if (fromUrl !== null) {
      void navigate(location.pathname, { replace: true, state: { token: fromUrl } });
    }
  }, [fromUrl, location.pathname, navigate]);

  return token;
}
