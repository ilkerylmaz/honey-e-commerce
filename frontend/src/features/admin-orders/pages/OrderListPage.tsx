import { keepPreviousData } from '@tanstack/react-query';
import { TriangleAlert, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router';
import { AdminPage } from '@/shared/admin/AdminPage';
import { Pagination } from '@/shared/admin/Pagination';
import { useAdminListOrders } from '@/shared/api/generated/endpoints/admin-orders/admin-orders';
import type { AdminOrderSummaryResponse } from '@/shared/api/generated/model';
import { formatDateTime } from '@/shared/lib/date';
import { formatPrice } from '@/shared/lib/money';
import { OrderStatusBadge } from '@/shared/order/OrderStatusBadge';
import { adminOrderPath } from '@/shared/order/paths';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { Skeleton } from '@/shared/ui/skeleton';
import { OrderFilterBar } from '../components/OrderFilterBar';
import { isFiltered, readFilters, toParams } from '../lib/filters';

/** One row on wide screens, a card below: number, time, recipient, pieces, state, total. */
const columns = 'xl:grid-cols-[9.5rem_11rem_minmax(0,1fr)_4.5rem_9rem_6.5rem]';

/** `/admin/siparisler` (spec F5 §5.1, §9): newest first, with all filters in the address bar. */
export function OrderListPage() {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = readFilters(searchParams);
  const orders = useAdminListOrders(toParams(filters), {
    // Customers order and other admins work while this page is open.
    query: { placeholderData: keepPreviousData, refetchOnMount: 'always' },
  });

  /** Any change but paging starts again from the first page. */
  const update = (changes: Record<string, string>) => {
    setSearchParams((previous) => {
      const next = new URLSearchParams(previous);
      next.delete('page');
      for (const [name, value] of Object.entries(changes)) {
        if (value === '') {
          next.delete(name);
        } else {
          next.set(name, value);
        }
      }
      return next;
    });
  };

  return (
    <AdminPage title={t('adminOrders.list.title')} lead={t('adminOrders.list.lead')}>
      <OrderFilterBar filters={filters} onChange={update} />
      {filters.user && (
        <p className="flex flex-wrap items-center gap-3 text-sm text-ink">
          {t('adminOrders.list.oneCustomer')}
          <Button variant="outline" onClick={() => update({ user: '' })}>
            <X aria-hidden="true" data-icon="inline-start" />
            {t('adminOrders.list.allCustomers')}
          </Button>
        </p>
      )}

      {orders.isPending ? (
        <div className="flex flex-col gap-2" role="status" aria-label={t('common.loading')}>
          {Array.from({ length: 5 }, (_, index) => (
            <Skeleton key={index} className="h-16 w-full rounded-control" />
          ))}
        </div>
      ) : orders.isError ? (
        <LoadError
          title={t('adminOrders.list.loadFailed')}
          error={orders.error}
          onRetry={() => void orders.refetch()}
        />
      ) : orders.data.content.length === 0 ? (
        <div className="flex flex-col items-start gap-3 rounded-card border border-dashed border-line bg-paper p-5">
          <p className="text-body text-muted-foreground">
            {isFiltered(filters) ? t('adminOrders.list.noResults') : t('adminOrders.list.empty')}
          </p>
          {(isFiltered(filters) || filters.page > 1) && (
            <Button variant="outline" onClick={() => setSearchParams({})}>
              {t('adminOrders.list.clearFilters')}
            </Button>
          )}
        </div>
      ) : (
        <>
          <p className="-mb-3 text-sm text-muted-foreground" role="status">
            {t('adminOrders.list.count', { count: orders.data.page.totalElements })}
          </p>
          <div className="xl:overflow-hidden xl:rounded-card xl:border xl:border-line xl:bg-surface">
            {/* Only for the eye: each value says by itself what it is. */}
            <div
              aria-hidden="true"
              className={`hidden gap-4 border-b border-line bg-cream/50 px-4 py-3 text-label font-semibold text-muted-foreground xl:grid ${columns}`}
            >
              <span>{t('adminOrders.list.column.number')}</span>
              <span>{t('adminOrders.list.column.placedAt')}</span>
              <span>{t('adminOrders.list.column.recipient')}</span>
              <span>{t('adminOrders.list.column.items')}</span>
              <span>{t('adminOrders.list.column.status')}</span>
              <span className="text-right">{t('adminOrders.list.column.total')}</span>
            </div>
            <ul
              aria-label={t('adminOrders.list.title')}
              className="flex flex-col gap-3 xl:gap-0 xl:divide-y xl:divide-line"
            >
              {orders.data.content.map((order) => (
                <OrderRow key={order.number} order={order} />
              ))}
            </ul>
          </div>
          <Pagination
            page={filters.page}
            totalPages={orders.data.page.totalPages}
            onPage={(page) => update({ page: page === 1 ? '' : String(page) })}
          />
        </>
      )}
    </AdminPage>
  );
}

function OrderRow({ order }: { order: AdminOrderSummaryResponse }) {
  const { t } = useTranslation();

  return (
    <li
      className={`grid grid-cols-[1fr_auto] items-center gap-x-4 gap-y-2 rounded-card border border-line bg-surface p-4 text-sm xl:rounded-none xl:border-0 xl:py-3 ${columns}`}
    >
      <Link className="link-text break-words" to={adminOrderPath(order.number)}>
        #{order.number}
      </Link>
      <p className="justify-self-end text-right text-muted-foreground xl:justify-self-start xl:text-left">
        {formatDateTime(order.placedAt)}
      </p>
      <p className="min-w-0 font-semibold break-words text-ink">{order.recipientName}</p>
      <p className="justify-self-end text-muted-foreground xl:justify-self-start">
        {t('adminOrders.list.pieces', { count: order.itemCount })}
      </p>
      <div className="flex flex-wrap items-center gap-1.5">
        <OrderStatusBadge status={order.status} />
        {order.refundOpen && (
          <span className="inline-flex items-center gap-1 rounded-[8px] bg-danger/10 px-2 py-1 text-label font-semibold whitespace-nowrap text-danger">
            <TriangleAlert aria-hidden="true" className="size-3" />
            {t('adminOrders.list.refundOpen')}
          </span>
        )}
      </div>
      <p className="justify-self-end font-semibold whitespace-nowrap text-ink">
        {formatPrice(order.grandTotal)}
      </p>
    </li>
  );
}
