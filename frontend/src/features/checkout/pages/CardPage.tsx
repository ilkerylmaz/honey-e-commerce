import { useTranslation } from 'react-i18next';
import { Navigate, useLocation, useParams } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { useGetOrder } from '@/shared/api/generated/endpoints/orders/orders';
import type { OrderResponse } from '@/shared/api/generated/model';
import { OrderLines } from '@/shared/order/OrderLines';
import { OrderTotals } from '@/shared/order/OrderTotals';
import { readOrderNumber } from '@/shared/order/paths';
import { LoadError } from '@/shared/ui/load-error';
import { ErrorNotice } from '@/shared/ui/notice';
import { BackLink } from '../components/BackLink';
import { CancelOrder } from '../components/CancelOrder';
import { CardForm } from '../components/CardForm';
import { CheckoutColumns, CheckoutPage, CheckoutSkeleton } from '../components/CheckoutPage';
import { ClosedOrder } from '../components/ClosedOrder';
import { Panel } from '../components/Panel';
import { PaymentTimer } from '../components/PaymentTimer';
import { ResultFrame } from '../components/ResultFrame';
import { CART_PATH, readSummarySearch, resultPath, SUMMARY_PATH } from '../lib/paths';
import { useTimeLeft } from '@/shared/lib/use-time-left';

/** `/odeme/kart/:orderNumber`: pays an order that waits for it (Figma "Ödeme · Kart"). */
export function CardPage() {
  const { t } = useTranslation();
  const { orderNumber } = useParams();
  // 'YOK' is no order, so the backend answers as for any unknown one.
  const order = useGetOrder(readOrderNumber(orderNumber) || 'YOK');

  if (order.data) {
    return <CardStep key={order.data.number} order={order.data} />;
  }
  return (
    <CheckoutPage step={3} title={t('checkout.card.title')}>
      {order.isPending ? (
        <CheckoutSkeleton />
      ) : order.error instanceof ApiError && order.error.status === 404 ? (
        <>
          <ErrorNotice>{t('checkout.card.notFound')}</ErrorNotice>
          <BackLink to={CART_PATH}>{t('checkout.backToCart')}</BackLink>
        </>
      ) : (
        <LoadError
          title={t('checkout.card.loadFailed')}
          error={order.error}
          onRetry={() => void order.refetch()}
        />
      )}
    </CheckoutPage>
  );
}

function CardStep({ order }: { order: OrderResponse }) {
  const { t } = useTranslation();
  const { state: navigationState } = useLocation();
  const left = useTimeLeft(order.reservedUntil);
  const { state } = order.payment;

  if (state === 'PAID' || state === 'PROCESSING') {
    return <Navigate replace to={resultPath(order.number)} />;
  }
  // The backend refuses a payment from this moment on, also before it closes the order.
  if (state === 'CLOSED' || left === 0) {
    return (
      <ResultFrame>
        <ClosedOrder order={order} />
      </ResultFrame>
    );
  }

  const total = (Date.parse(order.reservedUntil) - Date.parse(order.placedAt)) / 1000;
  const { districtName, cityName } = order.shippingAddress;
  return (
    <CheckoutPage step={3} title={t('checkout.card.title')}>
      <CheckoutColumns
        main={
          <>
            <PaymentTimer left={left} total={total} />
            <CardForm
              order={order}
              cancel={(busy) => <CancelOrder number={order.number} disabled={busy} />}
            />
          </>
        }
        side={
          <>
            <Panel tone="cream" title={t('checkout.summary.title')}>
              <OrderLines lines={order.items} />
              <div className="border-t border-line pt-4">
                <OrderTotals
                  subtotal={order.subtotal}
                  shippingFee={order.shippingFee}
                  total={order.grandTotal}
                />
              </div>
              <div className="flex flex-col gap-1 rounded-control bg-paper p-3 text-sm">
                <p className="font-semibold text-ink">
                  {t('checkout.summary.orderNumber', { number: order.number })}
                </p>
                <p className="break-words text-muted-foreground">
                  {t('checkout.summary.deliveryTo', {
                    place: t('account.addresses.place', { district: districtName, city: cityName }),
                  })}
                </p>
              </div>
            </Panel>
            <BackLink to={`${SUMMARY_PATH}${readSummarySearch(navigationState)}`}>
              {t('checkout.card.backToSummary')}
            </BackLink>
          </>
        }
      />
    </CheckoutPage>
  );
}
