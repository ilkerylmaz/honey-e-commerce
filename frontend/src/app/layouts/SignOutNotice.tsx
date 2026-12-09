import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuthStore } from '@/shared/auth/auth-store';
import { signOut } from '@/shared/auth/session';
import { Alert, AlertDescription } from '@/shared/ui/alert';

/**
 * Shown when signing out ended the session here but the server did not confirm it, wherever the
 * sign-out started (header or account menu). Retrying sends the logout request again.
 */
export function SignOutNotice() {
  const { t } = useTranslation();
  const failed = useAuthStore((state) => state.signOutFailed);
  const [retrying, setRetrying] = useState(false);

  if (!failed) {
    return null;
  }

  return (
    <div className="mx-auto w-full max-w-[1440px] px-4 pt-4 md:px-16">
      <Alert variant="destructive" role="alert">
        <AlertDescription className="flex flex-wrap items-center gap-x-4 gap-y-1">
          <span>{t('nav.logoutFailed')}</span>
          <button
            type="button"
            className="inline-flex min-h-10 items-center font-semibold underline underline-offset-4 disabled:opacity-60"
            disabled={retrying}
            onClick={() => {
              setRetrying(true);
              // A new failure keeps the notice; the error itself needs no further handling here.
              void signOut()
                .catch(() => {})
                .finally(() => setRetrying(false));
            }}
          >
            {t('common.retry')}
          </button>
        </AlertDescription>
      </Alert>
    </div>
  );
}
