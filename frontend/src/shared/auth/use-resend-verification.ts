import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError } from '@/shared/api/api-error';
import { errorMessageKey } from '@/shared/api/error-message-key';
import { useResendVerification } from '@/shared/api/generated/endpoints/auth/auth';
import { getProfileQueryKey } from '@/shared/api/generated/endpoints/me/me';

/** Asks for a new verification mail. `feedback` says how it went, for a status region. */
export function useResendVerificationMail() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [alreadyVerified, setAlreadyVerified] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(null);
  const resend = useResendVerification({
    mutation: {
      onSuccess: () => setFeedback(t('layout.emailBanner.sent')),
      onError: (error) => {
        if (error instanceof ApiError && error.code === 'AUTH_EMAIL_ALREADY_VERIFIED') {
          setAlreadyVerified(true);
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

  return {
    send: () => {
      setFeedback(null);
      resend.mutate();
    },
    isPending: resend.isPending,
    feedback,
    alreadyVerified,
  };
}
