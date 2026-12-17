import { useInfiniteQuery } from '@tanstack/react-query';
import { Package } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { getListOrdersQueryKey, listOrders } from '@/shared/api/generated/endpoints/orders/orders';
import type { OrderSummaryResponse } from '@/shared/api/generated/model';
import { formatDate } from '@/shared/lib/date';
import { formatPrice } from '@/shared/lib/money';
import { OrderStatusBadge } from '@/shared/order/OrderStatusBadge';
import { cardPath, orderPath } from '@/shared/order/paths';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { AccountSection } from '../components/AccountSection';

const PAGE_SIZE = 10;

/** One row on wide screens, a card below: number, date, status, total. */
const columns = 'xl:grid-cols-[1.4fr_1fr_1fr_6rem]';

/** `/hesabim/siparisler`: newest first (the backend's order). */
export function OrdersPage() {
  const { t } = useTranslation();
  const orders = useInfiniteQuery({
    // The suffix keeps these pages apart from a plain useListOrders cache entry.
    queryKey: [...getListOrdersQueryKey(), 'pages'],
    queryFn: ({ pageParam, signal }) =>
      listOrders({ page: pageParam, size: PAGE_SIZE }, { signal }),
    initialPageParam: 0,
    getNextPageParam: (last) =>
      last.page.number + 1 < last.page.totalPages ? last.page.number + 1 : undefined,
    // An order may have been paid, or have run out, since it was last looked at.
    refetchOnMount: 'always',
  });
  const loaded = orders.data?.pages.flatMap((page) => page.content) ?? [];

  return (
    <AccountSection title={t('account.orders.title')} lead={t('account.orders.lead')}>
      {loaded.length > 0 ? (
        <>
          <div className="xl:overflow-hidden xl:rounded-[20px] xl:border xl:border-line">
            {/* Only for the eye: each value says by itself what it is. */}
            <div
              aria-hidden="true"
              className={`hidden gap-4 bg-cream px-4 py-4 text-sm font-semibold text-muted-foreground xl:grid ${columns}`}
            >
              <span>{t('account.orders.columns.order')}</span>
              <span>{t('account.orders.columns.date')}</span>
              <span>{t('account.orders.columns.status')}</span>
              <span>{t('account.orders.columns.total')}</span>
            </div>
            <ul className="flex flex-col gap-3 xl:gap-0 xl:divide-y xl:divide-line">
              {loaded.map((order) => (
                <OrderRow key={order.number} order={order} />
              ))}
            </ul>
          </div>
          {orders.isFetchNextPageError && (
            <LoadError
              title={t('account.orders.loadMoreFailed')}
              error={orders.error}
              onRetry={() => void orders.fetchNextPage()}
            />
          )}
          {orders.hasNextPage && !orders.isFetchNextPageError && (
            <Button
              variant="outline"
              size="lg"
              className="self-center"
              disabled={orders.isFetching}
              onClick={() => void orders.fetchNextPage()}
            >
              {orders.isFetchingNextPage
                ? t('account.orders.loadingMore')
                : t('account.orders.loadMore')}
            </Button>
          )}
        </>
      ) : orders.isError ? (
        <LoadError
          title={t('account.orders.loadFailed')}
          error={orders.error}
          onRetry={() => void orders.refetch()}
        />
      ) : orders.isPending ? (
        <LoadingScreen />
      ) : (
        <div className="flex flex-col items-start gap-3 rounded-[20px] border border-line bg-paper p-6">
          <Package aria-hidden="true" className="size-6 text-link" />
          <h3 className="font-sans text-lg font-semibold text-ink">
            {t('account.orders.emptyTitle')}
          </h3>
          <p className="text-body text-muted-foreground">{t('account.orders.emptyText')}</p>
          <Button asChild size="lg" className="mt-1">
            <Link to="/">{t('account.orders.browse')}</Link>
          </Button>
        </div>
      )}
    </AccountSection>
  );
}

function OrderRow({ order }: { order: OrderSummaryResponse }) {
  const { t } = useTranslation();

  return (
    <li className="flex flex-col gap-3 rounded-[20px] border border-line bg-paper p-4 xl:rounded-none xl:border-0">
      <div className={`grid grid-cols-[1fr_auto] items-center gap-x-4 gap-y-2 ${columns}`}>
        <Link className="link-text break-words" to={orderPath(order.number)}>
          #{order.number}
        </Link>
        <p className="justify-self-end text-control text-muted-foreground xl:justify-self-start xl:text-ink">
          {formatDate(order.placedAt)}
        </p>
        <OrderStatusBadge status={order.status} />
        <p className="justify-self-end font-semibold whitespace-nowrap text-ink xl:justify-self-start">
          {formatPrice(order.grandTotal)}
        </p>
      </div>
      {order.status === 'PENDING_PAYMENT' && (
        <Button asChild className="self-stretch sm:self-start">
          <Link to={cardPath(order.number)}>
            {t('account.orders.completePayment')}
            {/* The label repeats on every such row; this names the order for screen readers. */}
            <span className="sr-only">: #{order.number}</span>
          </Link>
        </Button>
      )}
    </li>
  );
}
