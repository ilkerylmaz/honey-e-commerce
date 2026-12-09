import { useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import { Outlet } from 'react-router';
import { bootstrapSession, syncSessionAcrossTabs, watchSessionOwner } from '@/shared/auth/session';

/** Root route: restores the session once and keeps it in step with the other tabs. */
export function AppRoot() {
  const queryClient = useQueryClient();

  useEffect(() => {
    void bootstrapSession();
    const stopSync = syncSessionAcrossTabs();
    // Nothing cached for one user may be shown to the next: drop every query when the user
    // signs out or another account takes over (also when the token came from another tab).
    // clear() alone would leave mounted queries showing the old data, so active queries are
    // reset (data dropped, refetched with the new token if still enabled) and the rest removed.
    const stopWatch = watchSessionOwner(() => {
      queryClient.getMutationCache().clear();
      queryClient.removeQueries({ type: 'inactive' });
      void queryClient.resetQueries();
    });
    return () => {
      stopSync();
      stopWatch();
    };
  }, [queryClient]);

  return <Outlet />;
}
