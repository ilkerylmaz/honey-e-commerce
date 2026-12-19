import { ArrowLeft, Check, Info } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { useGetOrder } from '@/shared/api/generated/endpoints/orders/orders';
import type { OrderAddressResponse, OrderResponse } from '@/shared/api/generated/model';
import { formatDateTime } from '@/shared/lib/date';
import { formatPrice } from '@/shared/lib/money';
import { formatPhone } from '@/shared/lib/phone';
import { useTimeLeft } from '@/shared/lib/use-time-left';
import { cardLabel } from '@/shared/order/card-label';
import { OrderLines } from '@/shared/order/OrderLines';
import { OrderStatusBadge } from '@/shared/order/OrderStatusBadge';
import { OrderTotals } from '@/shared/order/OrderTotals';
import { cardPath, ORDERS_PATH, readOrderNumber } from '@/shared/order/paths';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { ErrorNotice } from '@/shared/ui/notice';
import { AccountSection } from '../components/AccountSection';

/** `/hesabim/siparisler/:no`: also shows the closed orders the list leaves out. */
export function OrderDetailPage() {
  const { t } = useTranslation();
  const { no } = useParams();
  // 'YOK' is no order, so the backend answers as for any unknown one.
  const order = useGetOrder(readOrderNumber(no) || 'YOK', { query: { refetchOnMount: 'always' } });
  const missing = order.error instanceof ApiError && order.error.status === 404;

  const back = (
    <Link className="link-text inline-flex items-center gap-2 self-start" to={ORDERS_PATH}>
      <ArrowLeft aria-hidden="true" className="size-4" />
      {t('account.orders.title')}
    </Link>
  );

  if (order.data && !missing) {
    return <Detail order={order.data} back={back} />;
  }
  return (
    <AccountSection
      title={
        missing
          ? t('account.orders.detail.notFoundTitle')
          : t('account.orders.detail.title', { number: no })
      }
    >
      {back}
      {missing ? (
        <ErrorNotice>{t('account.orders.detail.notFound')}</ErrorNotice>
      ) : order.isError ? (
        <LoadError
          title={t('account.orders.detail.loadFailed')}
          error={order.error}
          onRetry={() => void order.refetch()}
        />
      ) : (
        <LoadingScreen />
      )}
    </AccountSection>
  );
}

function Detail({ order, back }: { order: OrderResponse; back: ReactNode }) {
  const { t } = useTranslation();
  // A count of products, not of money.
  const count = order.items.reduce((sum, item) => sum + item.quantity, 0);
  const { cardAssociation, cardLast4 } = order.payment;
  const card = cardLast4 ? cardLabel(t, cardAssociation, cardLast4) : null;
  const { shippingAddress, billingAddress } = order;
  const sameAddress = (
    ['fullName', 'phone', 'cityName', 'districtName', 'addressLine', 'postalCode'] as const
  ).every((field) => shippingAddress[field] === billingAddress[field]);

  return (
    <AccountSection
      title={t('account.orders.detail.title', { number: order.number })}
      lead={[
        formatDateTime(order.placedAt),
        t('account.orders.detail.itemCount', { count }),
        formatPrice(order.grandTotal),
      ].join(' · ')}
      action={<OrderStatusBadge status={order.status} />}
    >
      {back}
      <Status order={order} card={card} />

      <section aria-labelledby="order-items" className="flex flex-col gap-4">
        <h3 id="order-items" className="text-2xl text-ink">
          {t('account.orders.detail.items', { count: order.items.length })}
        </h3>
        <OrderLines lines={order.items} size="md" />
      </section>

      <div className="grid items-start gap-6 xl:grid-cols-2">
        <section aria-labelledby="order-addresses" className="flex flex-col gap-3">
          <h3 id="order-addresses" className="text-2xl text-ink">
            {t('account.orders.detail.addresses')}
          </h3>
          <Address title={t('account.orders.detail.shipping')} address={shippingAddress} />
          <Address
            title={t('account.orders.detail.billing')}
            address={billingAddress}
            note={sameAddress ? t('account.orders.detail.billingSame') : undefined}
          />
          {order.customerNote && (
            <Panel title={t('account.orders.detail.note')}>
              <p className="text-sm break-words text-ink">{order.customerNote}</p>
            </Panel>
          )}
        </section>

        <section aria-labelledby="order-totals" className="flex flex-col gap-3">
          <h3 id="order-totals" className="text-2xl text-ink">
            {t('account.orders.detail.totals')}
          </h3>
          <div className="flex flex-col gap-4 rounded-[20px] bg-cream p-4">
            {card && (
              <dl className="flex items-center justify-between gap-4 border-b border-line pb-4 text-control">
                <dt className="text-muted-foreground">{t('account.orders.detail.card')}</dt>
                <dd className="font-semibold text-ink">{card}</dd>
              </dl>
            )}
            <OrderTotals
              subtotal={order.subtotal}
              shippingFee={order.shippingFee}
              total={order.grandTotal}
            />
          </div>
        </section>
      </div>
    </AccountSection>
  );
}

/** What has happened to the order, and what the customer can still do about it. */
function Status({ order, card }: { order: OrderResponse; card: string | null }) {
  const { t } = useTranslation();
  const left = useTimeLeft(order.reservedUntil);
  const { state, lastFailure } = order.payment;
  const payable = state === 'AWAITING' && left > 0;
  const { shipment } = order;
  const amount = formatPrice(order.grandTotal);

  return (
    <section
      aria-labelledby="order-status"
      className="flex flex-col gap-4 rounded-[20px] border border-line bg-paper p-4"
    >
      <h3 id="order-status" className="text-2xl text-ink">
        {t('account.orders.detail.status')}
      </h3>
      <ol className="flex flex-col gap-3">
        <Step title={t('account.orders.detail.placed')} text={formatDateTime(order.placedAt)} />
        {order.paidAt && (
          <Step
            title={t('account.orders.detail.paid')}
            text={[formatDateTime(order.paidAt), card].filter(Boolean).join(' · ')}
          />
        )}
        {shipment && (
          <Step
            title={t('account.orders.detail.shipped')}
            text={formatDateTime(shipment.shippedAt)}
          >
            {shipment.carrier && (
              <p>{t('account.orders.detail.carrier', { carrier: shipment.carrier })}</p>
            )}
            {shipment.trackingNumber && (
              <p>
                {t('account.orders.detail.trackingNumber', { number: shipment.trackingNumber })}
              </p>
            )}
          </Step>
        )}
        {order.deliveredAt && (
          <Step
            title={t('account.orders.detail.delivered')}
            text={formatDateTime(order.deliveredAt)}
          />
        )}
        {order.refundedAt && (
          <Step title={t('account.orders.detail.refunded')} text={formatDateTime(order.refundedAt)}>
            <p>
              {card
                ? t('account.orders.detail.refundedText', { amount, card })
                : t('account.orders.detail.refundedNoCard', { amount })}
            </p>
          </Step>
        )}
      </ol>
      <p className="flex items-start gap-2.5 text-control text-ink">
        <Info aria-hidden="true" className="mt-0.5 size-4 shrink-0 text-link" />
        {state === 'AWAITING' && !payable
          ? t('account.orders.detail.timeUp')
          : state === 'PROCESSING'
            ? t('account.orders.detail.processing')
            : t(`account.orders.detail.statusText.${order.status}`)}
      </p>
      {payable && lastFailure && <ErrorNotice>{t(`paymentFailure.${lastFailure}`)}</ErrorNotice>}
      {payable && (
        <Button asChild size="lg" className="sm:self-start">
          <Link to={cardPath(order.number)}>{t('account.orders.completePayment')}</Link>
        </Button>
      )}
      <Link className="link-text self-start" to="/iletisim">
        {t('account.orders.detail.contact')}
      </Link>
    </section>
  );
}

function Step({ title, text, children }: { title: string; text: string; children?: ReactNode }) {
  return (
    <li className="flex items-start gap-3">
      <span
        aria-hidden="true"
        className="flex size-6 shrink-0 items-center justify-center rounded-full bg-forest text-paper"
      >
        <Check className="size-3.5" />
      </span>
      <div className="flex min-w-0 flex-col">
        <p className="text-control font-semibold text-ink">{title}</p>
        <p className="text-sm text-muted-foreground">{text}</p>
        {children && <div className="text-sm break-words text-ink">{children}</div>}
      </div>
    </li>
  );
}

function Panel({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-1 rounded-[16px] border border-line bg-paper p-3.5">
      <h4 className="eyebrow font-sans">{title}</h4>
      {children}
    </div>
  );
}

function Address({
  title,
  address,
  note,
}: {
  title: string;
  address: OrderAddressResponse;
  note?: string;
}) {
  const { t } = useTranslation();

  return (
    <Panel title={title}>
      {note && <p className="text-control font-semibold text-ink">{note}</p>}
      <p className="text-sm break-words text-muted-foreground">
        {t('checkout.address.person', {
          name: address.fullName,
          phone: formatPhone(address.phone),
        })}
      </p>
      <p className="text-sm break-words text-ink">
        {t('checkout.address.full', {
          line: address.addressLine,
          district: address.districtName,
          city: address.cityName,
        })}
      </p>
    </Panel>
  );
}
