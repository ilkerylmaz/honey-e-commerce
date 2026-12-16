import { useTranslation } from 'react-i18next';
import { useLocation } from 'react-router';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { useResendVerificationMail } from '@/shared/auth/use-resend-verification';

/** The address step of the checkout says it itself, as a reason it cannot go on (spec F4 §9). */
const PAGE_WITH_ITS_OWN_NOTICE = '/odeme/adres';

/** Under the store header while the signed-in user's address is unverified (spec F1 §9). */
export function EmailVerificationBanner() {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  const { pathname } = useLocation();
  const resend = useResendVerificationMail();

  if (
    !profile ||
    profile.emailVerified ||
    resend.alreadyVerified ||
    pathname === PAGE_WITH_ITS_OWN_NOTICE
  ) {
    return null;
  }

  return (
    <div className="border-b border-line bg-cream">
      <div className="mx-auto flex max-w-[1440px] flex-wrap items-center gap-x-4 gap-y-1 px-4 py-2 text-sm text-ink md:px-16">
        <p>{t('layout.emailBanner.text')}</p>
        <button
          type="button"
          className="link-text inline-flex min-h-10 items-center disabled:opacity-60"
          disabled={resend.isPending}
          onClick={resend.send}
        >
          {resend.isPending ? t('layout.emailBanner.sending') : t('layout.emailBanner.resend')}
        </button>
        <p role="status" className="text-muted-foreground">
          {resend.feedback}
        </p>
      </div>
    </div>
  );
}
