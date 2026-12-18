import { useTranslation } from 'react-i18next';
import { ApiError } from '@/shared/api/api-error';
import type { RefundResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { formatPrice } from '@/shared/lib/money';

/** What the page says after an action. */
export type ActionNotice = { tone: 'success' | 'error'; text: string };

/** Another admin was faster, or a refund is open: the order is not what the page showed. */
export const isConflict = (error: unknown): error is ApiError =>
  error instanceof ApiError && error.status === 409;

/** No answer, or a broken one: the request may have been carried out all the same. */
export const isUncertain = (error: unknown): boolean =>
  !(error instanceof ApiError) || error.status >= 500;

export function useActionMessages() {
  const { t } = useTranslation();
  const failureMessage = useFailureMessage();

  return {
    conflict: (error: unknown): ActionNotice => ({
      tone: 'error',
      text: `${failureMessage(error)} ${t('adminOrders.reloaded')}`,
    }),

    /** A request about money that failed. "Try again" would be bad advice if nobody knows how it ended. */
    moneyFailure: (error: unknown): ActionNotice => ({
      tone: 'error',
      text: isUncertain(error)
        ? t('adminOrders.refund.noAnswer')
        : `${failureMessage(error)} ${t('adminOrders.reloaded')}`,
    }),

    /** The answer to a refund is 200 whatever the provider said (spec F5 §5.3). */
    refund: (refund: RefundResponse, card: string | null): ActionNotice => {
      if (refund.status === 'SUCCEEDED') {
        return {
          tone: 'success',
          text: t(`adminOrders.refund.done.${refund.purpose}`, {
            amount: formatPrice(refund.amount),
            card: card ?? t('adminOrders.refund.card'),
          }),
        };
      }
      return {
        tone: 'error',
        text:
          refund.status === 'FAILED'
            ? t('adminOrders.refund.failed', {
                reason: t(`adminOrders.refund.failure.${refund.failureCode ?? 'REFUSED'}`),
              })
            : t('adminOrders.refund.unclear'),
      };
    },
  };
}
