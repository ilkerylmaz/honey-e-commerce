import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';

function noticeFrom<N extends string>(state: unknown, names: readonly N[]): N | null {
  if (typeof state !== 'object' || state === null || !('notice' in state)) {
    return null;
  }
  const { notice } = state;
  return names.find((name) => name === notice) ?? null;
}

/**
 * A one-off message a page leaves for the next one through navigation state, e.g.
 * `navigate('/', { state: { notice: 'accountDeleted' } })`.
 *
 * Returns the notice while the user stays on the page it was sent to. Once received, it is removed
 * from the history entry, so a reload or coming back later does not show it again.
 */
export function useRouteNotice<N extends string>(names: readonly N[]): N | null {
  const location = useLocation();
  const navigate = useNavigate();
  const incoming = noticeFrom(location.state, names);
  const [shown, setShown] = useState<{ notice: N; pathname: string } | null>(null);

  // Adjusting state while rendering (not in an effect): keep the notice for this page only.
  if (incoming && (shown?.notice !== incoming || shown.pathname !== location.pathname)) {
    setShown({ notice: incoming, pathname: location.pathname });
  } else if (!incoming && shown && shown.pathname !== location.pathname) {
    setShown(null);
  }

  const { pathname, search, hash } = location;
  useEffect(() => {
    if (incoming) {
      void navigate({ pathname, search, hash }, { replace: true, state: null });
    }
  }, [incoming, pathname, search, hash, navigate]);

  return shown && shown.pathname === location.pathname ? shown.notice : null;
}
