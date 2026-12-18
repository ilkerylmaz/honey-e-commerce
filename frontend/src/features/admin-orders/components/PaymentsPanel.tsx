import { useTranslation } from 'react-i18next';
import { Facts } from '@/shared/admin/Facts';
import { Panel, PanelTitle } from '@/shared/admin/AdminPage';
import type {
  AdminOrderPaymentsResponse,
  AdminOrderResponse,
  AdminPaymentResponse,
  RefundResponse,
} from '@/shared/api/generated/model';
import { formatDateTime } from '@/shared/lib/date';
import { formatPrice } from '@/shared/lib/money';
import { cardLabel } from '@/shared/order/card-label';

type PaymentsPanelProps = {
  order: AdminOrderResponse;
  payments: AdminOrderPaymentsResponse;
};

/** Every attempt to pay and to give back, with the provider's numbers to find them in its panel. */
export function PaymentsPanel({ order, payments }: PaymentsPanelProps) {
  const { t } = useTranslation();

  return (
    <Panel aria-labelledby="order-payments">
      <PanelTitle id="order-payments">{t('adminOrders.payments.title')}</PanelTitle>
      {payments.payments.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t('adminOrders.payments.none')}</p>
      ) : (
        <ul className="flex flex-col gap-5">
          {payments.payments.map((payment) => (
            <PaymentItem key={payment.attemptNo} payment={payment} />
          ))}
        </ul>
      )}
      {payments.refunds.length > 0 && (
        <>
          <h3 className="border-t border-line pt-5 font-sans text-body font-semibold text-ink">
            {t('adminOrders.refund.listTitle')}
          </h3>
          <ul className="flex flex-col gap-5">
            {payments.refunds.map((refund) => (
              <RefundItem key={refund.refundNo} refund={refund} order={order} />
            ))}
          </ul>
        </>
      )}
    </Panel>
  );
}

function PaymentItem({ payment }: { payment: AdminPaymentResponse }) {
  const { t } = useTranslation();
  return (
    <li className="flex flex-col gap-2">
      <p className="text-control font-semibold text-ink">
        {t('adminOrders.payments.attempt', { no: payment.attemptNo })}:{' '}
        {t(`adminOrders.payments.status.${payment.status}`)}
      </p>
      <Facts
        items={[
          [t('adminOrders.refund.amount'), formatPrice(payment.amount)],
          [
            t('adminOrders.payments.card'),
            payment.cardLast4 && cardLabel(t, payment.cardAssociation, payment.cardLast4),
          ],
          [t('adminOrders.payments.provider'), t(`adminOrders.payments.name.${payment.provider}`)],
          [t('adminOrders.payments.providerNumber'), payment.providerPaymentId],
          [
            t('adminOrders.payments.failure'),
            payment.failureCode && t(`adminOrders.payments.failureText.${payment.failureCode}`),
          ],
          [t('adminOrders.payments.errorCode'), payment.providerErrorCode],
          [t('adminOrders.payments.startedAt'), formatDateTime(payment.createdAt)],
          [
            t('adminOrders.payments.completedAt'),
            payment.completedAt && formatDateTime(payment.completedAt),
          ],
        ]}
      />
    </li>
  );
}

function RefundItem({ refund, order }: { refund: RefundResponse; order: AdminOrderResponse }) {
  const { t } = useTranslation();
  // Shipping is none of the order's items.
  const itemName = (id: string | undefined) =>
    order.items.find((item) => item.id === id)?.productName ?? t('adminOrders.refund.shipping');

  return (
    <li className="flex flex-col gap-2">
      <p className="text-control font-semibold text-ink">
        {t(`adminOrders.refund.purpose.${refund.purpose}`, { no: refund.refundNo })}:{' '}
        {t(`adminOrders.refund.status.${refund.status}`)}
      </p>
      <Facts
        items={[
          [t('adminOrders.refund.amount'), formatPrice(refund.amount)],
          [t('adminOrders.refund.reason'), refund.reason],
          [
            t('adminOrders.payments.failure'),
            refund.failureCode && t(`adminOrders.refund.failure.${refund.failureCode}`),
          ],
          [t('adminOrders.payments.errorCode'), refund.providerErrorCode],
          [t('adminOrders.refund.reference'), refund.providerRef],
          [
            t('adminOrders.refund.stock'),
            t(refund.restock ? 'adminOrders.refund.stockBack' : 'adminOrders.refund.stockNotBack'),
          ],
          [t('adminOrders.refund.createdBy'), refund.createdBy],
          [t('adminOrders.refund.resolvedBy'), refund.resolvedBy],
          [t('adminOrders.payments.startedAt'), formatDateTime(refund.createdAt)],
          [
            t('adminOrders.payments.completedAt'),
            refund.completedAt && formatDateTime(refund.completedAt),
          ],
        ]}
      />
      {refund.items.length > 0 && (
        <ul
          aria-label={t('adminOrders.refund.items')}
          className="flex flex-col gap-1.5 rounded-control bg-paper p-3 text-sm"
        >
          {refund.items.map((item) => (
            <li key={item.providerTransactionId} className="flex justify-between gap-4">
              <span className="min-w-0 break-words text-ink">
                {itemName(item.orderItemId)}
                <span className="block text-label text-muted-foreground">
                  {t('adminOrders.refund.itemNumber', { number: item.providerTransactionId })}
                </span>
              </span>
              <span className="text-right">
                <span className="block font-semibold text-ink">{formatPrice(item.amount)}</span>
                {t(`adminOrders.refund.itemStatus.${item.status}`)}
              </span>
            </li>
          ))}
        </ul>
      )}
    </li>
  );
}
