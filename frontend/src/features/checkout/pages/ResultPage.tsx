import { useQueryClient } from '@tanstack/react-query';
import { Check, CircleHelp, Hourglass, Info, RefreshCw, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { getGetCartQueryKey } from '@/shared/api/generated/endpoints/cart/cart';
import { useGetOrder } from '@/shared/api/generated/endpoints/orders/orders';
import type { OrderResponse } from '@/shared/api/generated/model';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { formatPrice } from '@/shared/lib/money';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { ClosedOrder } from '../components/ClosedOrder';
import { ResultCard, ResultDetails, ResultPoint } from '../components/ResultCard';
import { ResultFrame } from '../components/ResultFrame';
import { CART_PATH, cardPath, ORDERS_PATH } from '../lib/paths';
import { useTimeLeft } from '../lib/use-time-left';

const POLL_MS = 3_000;
const POLL_FOR_MS = 60_000;

/**
 * `/odeme/sonuc?siparis=…`: where the bank sends the customer back to. The address says only which
 * order; how the payment went is asked from the backend.
 */
export function ResultPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [params] = useSearchParams();
  const number = params.get('siparis') ?? '';
  const [polling, setPolling] = useState(true);
  const order = useGetOrder(number, {
    query: {
      enabled: number !== '',
      // It may have been cached before the customer went to the bank.
      refetchOnMount: 'always',
      refetchInterval: (query) =>
        polling && query.state.data?.payment.state === 'PROCESSING' ? POLL_MS : false,
    },
  });
  const state = order.data?.payment.state;

  useEffect(() => {
    if (state !== 'PROCESSING' || !polling) {
      return;
    }
    const timer = setTimeout(() => setPolling(false), POLL_FOR_MS);
    return () => clearTimeout(timer);
  }, [state, polling]);

  // What was ordered has left the cart.
  useEffect(() => {
    if (state === 'PAID') {
      void queryClient.invalidateQueries({ queryKey: getGetCartQueryKey() });
    }
  }, [state, queryClient]);

  const missing = number === '' || (order.error instanceof ApiError && order.error.status === 404);
  return (
    <ResultFrame paid={state === 'PAID'}>
      {missing ? (
        <ResultCard
          icon={CircleHelp}
          tone="neutral"
          title={t('checkout.result.missingTitle')}
          text={t('checkout.result.missingText')}
          actions={<OrdersButton primary />}
        />
      ) : order.data ? (
        <Result
          order={order.data}
          polling={polling}
          refreshing={order.isFetching}
          onRefresh={() => {
            setPolling(true);
            void order.refetch();
          }}
        />
      ) : order.isError ? (
        <LoadError
          title={t('checkout.card.loadFailed')}
          error={order.error}
          onRetry={() => void order.refetch()}
        />
      ) : (
        <LoadingScreen />
      )}
    </ResultFrame>
  );
}

type ResultProps = {
  order: OrderResponse;
  polling: boolean;
  refreshing: boolean;
  onRefresh: () => void;
};

function Result(props: ResultProps) {
  const { order } = props;
  const left = useTimeLeft(order.reservedUntil);
  switch (order.payment.state) {
    case 'PAID':
      return <Paid order={order} />;
    case 'PROCESSING':
      return <Processing {...props} />;
    case 'AWAITING':
      return left === 0 ? <ClosedOrder order={order} /> : <Failed order={order} />;
    case 'CLOSED':
      return <ClosedOrder order={order} />;
  }
}

function OrdersButton({ primary = false }: { primary?: boolean }) {
  const { t } = useTranslation();
  return (
    <Button asChild size="lg" variant={primary ? 'default' : 'outline'}>
      <Link to={ORDERS_PATH}>{t('checkout.ordersLink')}</Link>
    </Button>
  );
}

/** The names iyzico uses. */
const BRANDS: Record<string, 'VISA' | 'MASTERCARD' | 'TROY' | 'AMEX'> = {
  VISA: 'VISA',
  MASTER_CARD: 'MASTERCARD',
  TROY: 'TROY',
  AMERICAN_EXPRESS: 'AMEX',
};

function Paid({ order }: { order: OrderResponse }) {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  const { cardAssociation, cardLast4 } = order.payment;
  const brand = cardAssociation && BRANDS[cardAssociation];
  const { fullName, districtName, cityName } = order.shippingAddress;
  const rows = [
    { label: t('checkout.result.number'), value: order.number },
    { label: t('checkout.result.amount'), value: formatPrice(order.grandTotal) },
    cardLast4 && {
      label: t('checkout.result.card'),
      value: [brand ? t(`order.cardBrand.${brand}`) : cardAssociation, `•••• ${cardLast4}`]
        .filter(Boolean)
        .join(' '),
    },
    {
      label: t('checkout.result.shippingAddress'),
      value: `${fullName} · ${t('account.addresses.place', { district: districtName, city: cityName })}`,
    },
  ].filter((row) => typeof row === 'object');

  return (
    <ResultCard
      icon={Check}
      tone="success"
      orderNumber={order.number}
      title={t('checkout.result.paidTitle')}
      text={
        profile &&
        (profile.firstName
          ? t('checkout.result.paidTextNamed', { name: profile.firstName, email: profile.email })
          : t('checkout.result.paidText', { email: profile.email }))
      }
      actions={
        <>
          <OrdersButton primary />
          <Button asChild variant="outline" size="lg">
            <Link to="/">{t('checkout.result.continueShopping')}</Link>
          </Button>
        </>
      }
    >
      <ResultDetails>
        <dl className="flex flex-col gap-3 text-control">
          {rows.map(({ label, value }) => (
            <div key={label} className="flex items-start justify-between gap-4">
              <dt className="text-muted-foreground">{label}</dt>
              <dd className="min-w-0 text-right font-semibold break-words text-ink">{value}</dd>
            </div>
          ))}
        </dl>
      </ResultDetails>
    </ResultCard>
  );
}

function Processing({ order, polling, refreshing, onRefresh }: ResultProps) {
  const { t } = useTranslation();
  return (
    <ResultCard
      icon={Hourglass}
      tone="waiting"
      orderNumber={order.number}
      title={t('checkout.result.processingTitle')}
      text={t(polling ? 'checkout.result.processingText' : 'checkout.result.processingPaused')}
      actions={
        <>
          <Button size="lg" disabled={refreshing && !polling} onClick={onRefresh}>
            <RefreshCw aria-hidden="true" data-icon="inline-start" />
            {t('checkout.result.refresh')}
          </Button>
          <OrdersButton />
        </>
      }
    >
      <ResultDetails>
        <h2 className="eyebrow font-sans">{t('checkout.result.processingSteps')}</h2>
        <ResultPoint title={t('checkout.result.stepSent')} />
        <ResultPoint
          state="current"
          icon={Hourglass}
          title={t('checkout.result.stepWaiting')}
          text={t('checkout.result.stepWaitingText')}
        />
        <ResultPoint
          state="next"
          title={t('checkout.result.stepConfirmed')}
          text={t('checkout.result.stepConfirmedText')}
        />
      </ResultDetails>
      <p className="flex w-full items-start gap-2.5 rounded-control bg-sage px-3.5 py-3 text-sm font-semibold text-forest">
        <Info aria-hidden="true" className="size-5 shrink-0" />
        {t('checkout.result.doNotPayAgain')}
      </p>
    </ResultCard>
  );
}

function Failed({ order }: { order: OrderResponse }) {
  const { t } = useTranslation();
  const { lastFailure } = order.payment;
  return (
    <ResultCard
      icon={X}
      tone="danger"
      orderNumber={order.number}
      title={t('checkout.result.failedTitle')}
      text={t('checkout.result.failedText')}
      actions={
        <>
          <Button asChild size="lg">
            <Link to={cardPath(order.number)}>
              <RefreshCw aria-hidden="true" data-icon="inline-start" />
              {t('checkout.result.retry')}
            </Link>
          </Button>
          <Button asChild variant="outline" size="lg">
            <Link to={CART_PATH}>{t('checkout.backToCart')}</Link>
          </Button>
        </>
      }
    >
      <ResultDetails danger>
        <div className="flex items-start gap-2.5 border-b border-line pb-3">
          <Info aria-hidden="true" className="size-5 shrink-0 text-danger" />
          <div className="min-w-0">
            <p className="text-control font-semibold text-danger">{t('checkout.result.reason')}</p>
            <p className="text-sm text-ink">
              {lastFailure ? t(`paymentFailure.${lastFailure}`) : t('checkout.result.noReason')}
            </p>
          </div>
        </div>
        <ResultPoint
          title={t('checkout.result.notCharged')}
          text={t('checkout.result.orderAmount', { amount: formatPrice(order.grandTotal) })}
        />
      </ResultDetails>
    </ResultCard>
  );
}
