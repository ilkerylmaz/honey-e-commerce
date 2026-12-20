import { useQueryClient } from '@tanstack/react-query';
import { type ComponentType, lazy, Suspense, useEffect } from 'react';
import { Outlet } from 'react-router';
import { bootstrapSession, syncSessionAcrossTabs, watchSessionOwner } from '@/shared/auth/session';
import { syncGuestCartAcrossTabs } from '@/shared/cart/guest-cart-store';
import { forgetCart, mergeGuestCartOnSignIn } from '@/shared/cart/merge';
import { Toaster } from '@/shared/ui/toaster';

// Not needed for the first page, and only decoration: if its file does not load, the shop goes without.
const PageTransition = lazy<ComponentType>(() =>
  import('./PageTransition').then(
    (module) => ({ default: module.PageTransition }),
    () => ({ default: () => null }),
  ),
);

/** Root route: restores the session once and keeps it and the cart in step with the other tabs. */
export function AppRoot() {
  const queryClient = useQueryClient();

  useEffect(() => {
    void bootstrapSession();
    const stopSync = syncSessionAcrossTabs();
    // Nothing cached for one user may be shown to the next: drop every query when the user
    // signs out or another account takes over (also when the token came from another tab).
    // clear() alone would leave mounted queries showing the old data, so active queries are
    // reset (data dropped, refetched with the new token if still enabled) and the rest removed.
    const stopCartSync = syncGuestCartAcrossTabs();
    const stopMerge = mergeGuestCartOnSignIn(queryClient);
    const stopWatch = watchSessionOwner(() => {
      forgetCart();
      queryClient.getMutationCache().clear();
      queryClient.removeQueries({ type: 'inactive' });
      void queryClient.resetQueries();
    });
    return () => {
      stopSync();
      stopCartSync();
      stopMerge();
      stopWatch();
    };
  }, [queryClient]);

  return (
    <>
      <Outlet />
      <Suspense fallback={null}>
        <PageTransition />
      </Suspense>
      <Toaster />
    </>
  );
}
