import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Navigate, Outlet, useLocation, useSearchParams } from 'react-router';
import { useAuthStore } from '@/shared/auth/auth-store';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { PageContent } from '@/shared/ui/page-content';
import { loginPathFor, safeNextPath } from '@/shared/auth/next-path';

/*
 * The guards only shape the user experience. The backend checks every request (PLAN §10.4).
 */

/** Signed-in users only; guests go to the login page and come back afterwards. */
export function RequireAuth() {
  const status = useAuthStore((state) => state.status);
  const location = useLocation();

  if (status === 'unknown') {
    return <LoadingScreen />;
  }
  if (status === 'anonymous') {
    return <Navigate replace to={loginPathFor(`${location.pathname}${location.search}`)} />;
  }
  return <Outlet />;
}

/** Use inside RequireAuth. Shows "no access" unless the profile has the permission. */
export function RequirePermission({ permission }: { permission: string }) {
  const { t } = useTranslation();
  const { profile, isProfileLoading } = useCurrentUser();

  if (isProfileLoading) {
    return <LoadingScreen />;
  }
  if (!profile?.permissions.includes(permission)) {
    return (
      <PageContent className="mx-auto max-w-5xl p-6">
        <title>{`${t('pages.forbidden.title')} · ${t('app.name')}`}</title>
        <h1 className="mb-2 text-section">{t('pages.forbidden.title')}</h1>
        <p className="text-muted-foreground">{t('pages.forbidden.description')}</p>
      </PageContent>
    );
  }
  return <Outlet />;
}

/** The navigation-state notice the login page shows after signing out on every device. */
export const SIGNED_OUT_EVERYWHERE = 'signedOutEverywhere';

const readNotice = (state: unknown) =>
  typeof state === 'object' && state !== null && 'notice' in state ? state.notice : undefined;

/**
 * Login and registration are for guests. Someone who arrives already signed in goes on to `next`
 * or the account page. Someone who signs in here is sent on by the login page itself, so the
 * decision is taken once, when the status is first known.
 */
export function GuestOnly() {
  const status = useAuthStore((state) => state.status);
  const [searchParams] = useSearchParams();
  // Sent here by `Tüm cihazlardan çıkış`: the session ends right after this page appears.
  const signingOut = readNotice(useLocation().state) === SIGNED_OUT_EVERYWHERE;
  const [arrivedSignedIn, setArrivedSignedIn] = useState<boolean | null>(() =>
    status === 'unknown' ? null : status === 'authenticated' && !signingOut,
  );

  if (arrivedSignedIn === null && status !== 'unknown') {
    setArrivedSignedIn(status === 'authenticated' && !signingOut);
  }

  if (arrivedSignedIn === null) {
    return <LoadingScreen />;
  }
  if (arrivedSignedIn) {
    return <Navigate replace to={safeNextPath(searchParams.get('next')) ?? '/hesabim'} />;
  }
  return <Outlet />;
}
