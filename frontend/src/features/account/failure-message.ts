import { useTranslation } from 'react-i18next';
import { ApiError } from '@/shared/api/api-error';
import { errorMessageKey } from '@/shared/api/error-message-key';

/**
 * The text for a failed account call, from its ProblemDetail `code`. A rate-limited call (`429`)
 * says how long to wait when the answer carried `Retry-After`.
 */
export function useFailureMessage() {
  const { t } = useTranslation();
  return (error: unknown) => {
    if (error instanceof ApiError && error.status === 429 && error.retryAfterSeconds) {
      return t('account.retryIn', { count: Math.max(1, Math.ceil(error.retryAfterSeconds / 60)) });
    }
    return t(errorMessageKey(error));
  };
}
