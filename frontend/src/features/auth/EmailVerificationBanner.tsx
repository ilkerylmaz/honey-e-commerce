import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError } from '@/shared/api/api-error';
import { errorMessageKey } from '@/shared/api/error-message-key';
import { useResendVerification } from '@/shared/api/generated/endpoints/auth/auth';
import { getProfileQueryKey } from '@/shared/api/generated/endpoints/me/me';
import { useCurrentUser } from '@/shared/auth/use-current-user';

/** Under the store header while the signed-in user's address is unverified (spec F1 §9). */
export function EmailVerificationBanner() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const { profile } = useCurrentUser();
  const [hidden, setHidden] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(null);
  const resend = useResendVerification({
    mutation: {
      onSuccess: () => setFeedback(t('layout.emailBanner.sent')),
      onError: (error) => {
        if (error instanceof ApiError && error.code === 'AUTH_EMAIL_ALREADY_VERIFIED') {
          setHidden(true);
          void queryClient.invalidateQueries({ queryKey: getProfileQueryKey() });
        } else if (error instanceof ApiError && error.status === 429) {
          const seconds = error.retryAfterSeconds;
          setFeedback(
            seconds
              ? t('layout.emailBanner.wait', { count: Math.max(1, Math.ceil(seconds / 60)) })
              : t('layout.emailBanner.waitUnknown'),
          );
        } else {
          setFeedback(t(errorMessageKey(error)));
        }
      },
    },
  });

  if (!profile || profile.emailVerified || hidden) {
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
          onClick={() => {
            setFeedback(null);
            resend.mutate();
          }}
        >
          {resend.isPending ? t('layout.emailBanner.sending') : t('layout.emailBanner.resend')}
        </button>
        <p role="status" className="text-muted-foreground">
          {feedback}
        </p>
      </div>
    </div>
  );
}
