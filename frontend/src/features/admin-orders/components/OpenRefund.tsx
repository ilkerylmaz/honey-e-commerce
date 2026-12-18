import { TriangleAlert } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { ActionNotice } from '@/shared/admin/action';
import { ConfirmDialog } from '@/shared/admin/ConfirmDialog';
import { Facts } from '@/shared/admin/Facts';
import {
  useAdminResolveRefund,
  useAdminRetryRefund,
} from '@/shared/api/generated/endpoints/admin-payments/admin-payments';
import type { AdminPaymentResponse, RefundResponse } from '@/shared/api/generated/model';
import { formatDateTime } from '@/shared/lib/date';
import { formatPrice } from '@/shared/lib/money';
import { useTimeLeft } from '@/shared/lib/use-time-left';
import { Button } from '@/shared/ui/button';
import { useActionMessages } from '../lib/messages';
import { useRefreshOrder } from '../lib/use-refresh-order';

/** The backend refuses a second request, and a verdict, so soon after the last request. */
const BUSY_MILLIS = 60_000;

type Choice = 'retry' | 'REFUNDED' | 'NOT_REFUNDED';

type OpenRefundProps = {
  number: string;
  refund: RefundResponse;
  /** The payment the money came from. */
  payment: AdminPaymentResponse | undefined;
  card: string | null;
  onDone: (notice: ActionNotice) => void;
};

/**
 * A refund nobody knows the result of: the order stands still until an admin asks the provider
 * again or says what its panel shows (spec F5 §5.3). Remount it after every request (`key`), the
 * countdown starts over.
 */
export function OpenRefund({ number, refund, payment, card, onDone }: OpenRefundProps) {
  const { t } = useTranslation();
  const refresh = useRefreshOrder(number);
  const messages = useActionMessages();
  const retry = useAdminRetryRefund();
  const resolve = useAdminResolveRefund();
  const [choice, setChoice] = useState<Choice | null>(null);
  const wait = useTimeLeft(new Date(Date.parse(refund.lastRequestAt) + BUSY_MILLIS).toISOString());
  const returned = refund.items.filter((item) => item.status === 'SUCCEEDED').length;
  const partly = returned > 0;

  const run = async (chosen: Choice) => {
    let result: RefundResponse;
    try {
      result = await (chosen === 'retry'
        ? retry.mutateAsync({ number })
        : resolve.mutateAsync({ number, data: { outcome: chosen } }));
    } catch (failure) {
      await refresh();
      onDone(messages.moneyFailure(failure));
      return;
    }
    await refresh();
    onDone(
      chosen === 'NOT_REFUNDED'
        ? { tone: 'success', text: t('adminOrders.openRefund.NOT_REFUNDED.done') }
        : messages.refund(result, card),
    );
  };

  const choices: Choice[] = ['retry', 'REFUNDED', ...(partly ? [] : (['NOT_REFUNDED'] as const))];

  return (
    <section
      aria-labelledby="open-refund"
      className="flex flex-col gap-4 rounded-card border border-danger/40 bg-danger/5 p-5 md:p-6"
    >
      <div className="flex items-start gap-3">
        <TriangleAlert aria-hidden="true" className="mt-1 size-5 shrink-0 text-danger" />
        <div className="flex flex-col gap-1.5">
          <h2 id="open-refund" className="font-sans text-lg font-semibold text-ink">
            {t('adminOrders.openRefund.title')}
          </h2>
          <p className="text-sm text-ink">{t('adminOrders.openRefund.text')}</p>
          {partly && (
            <p className="text-sm font-semibold text-danger">
              {t('adminOrders.openRefund.partly', {
                done: returned,
                total: refund.items.length,
              })}
            </p>
          )}
        </div>
      </div>
      <Facts
        items={[
          [t('adminOrders.refund.amount'), formatPrice(refund.amount)],
          [t('adminOrders.payments.providerNumber'), payment?.providerPaymentId],
          [t('adminOrders.refund.lastRequest'), formatDateTime(refund.lastRequestAt)],
          [t('adminOrders.payments.errorCode'), refund.providerErrorCode],
        ]}
      />
      <div className="flex flex-wrap gap-3">
        {choices.map((option) => (
          <Button
            key={option}
            variant={option === 'retry' ? 'default' : 'outline'}
            disabled={wait > 0}
            onClick={() => setChoice(option)}
          >
            {t(`adminOrders.openRefund.${option}.button`)}
          </Button>
        ))}
      </div>
      {wait > 0 && (
        <p className="text-sm text-muted-foreground">
          {t('adminOrders.openRefund.wait', { count: wait })}
        </p>
      )}
      {choice && (
        <ConfirmDialog
          title={t(`adminOrders.openRefund.${choice}.title`)}
          text={t(`adminOrders.openRefund.${choice}.text`)}
          confirm={t(`adminOrders.openRefund.${choice}.button`)}
          danger={choice !== 'retry'}
          onConfirm={() => run(choice)}
          onClose={() => setChoice(null)}
        />
      )}
    </section>
  );
}
