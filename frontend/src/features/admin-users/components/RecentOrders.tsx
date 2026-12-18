import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Panel, PanelTitle } from '@/shared/admin/AdminPage';
import { useAdminListOrders } from '@/shared/api/generated/endpoints/admin-orders/admin-orders';
import { formatDateTime } from '@/shared/lib/date';
import { formatPrice } from '@/shared/lib/money';
import { OrderStatusBadge } from '@/shared/order/OrderStatusBadge';
import { adminOrderPath, customerOrdersPath } from '@/shared/order/paths';
import { LoadError } from '@/shared/ui/load-error';
import { Skeleton } from '@/shared/ui/skeleton';

const COUNT = 5;

/** The last orders of an account. Only for admins with `order:manage`. */
export function RecentOrders({ userId }: { userId: string }) {
  const { t } = useTranslation();
  const orders = useAdminListOrders(
    { userId, page: 0, size: COUNT },
    { query: { refetchOnMount: 'always' } },
  );

  return (
    <Panel aria-labelledby="user-orders">
      <PanelTitle id="user-orders">{t('adminUsers.orders.title')}</PanelTitle>
      {orders.isPending ? (
        <div role="status" aria-label={t('common.loading')}>
          <Skeleton className="h-24 w-full rounded-control" />
        </div>
      ) : orders.isError ? (
        <LoadError
          title={t('adminUsers.orders.loadFailed')}
          error={orders.error}
          onRetry={() => void orders.refetch()}
        />
      ) : orders.data.content.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t('adminUsers.orders.empty')}</p>
      ) : (
        <>
          <ul aria-labelledby="user-orders" className="flex flex-col divide-y divide-line">
            {orders.data.content.map((order) => (
              <li
                key={order.number}
                className="grid grid-cols-[1fr_auto] items-center gap-x-4 gap-y-2 py-3 text-sm first:pt-0 last:pb-0"
              >
                <Link className="link-text break-words" to={adminOrderPath(order.number)}>
                  #{order.number}
                </Link>
                <p className="text-right font-semibold whitespace-nowrap text-ink">
                  {formatPrice(order.grandTotal)}
                </p>
                <p className="text-muted-foreground">{formatDateTime(order.placedAt)}</p>
                <div className="justify-self-end">
                  <OrderStatusBadge status={order.status} />
                </div>
              </li>
            ))}
          </ul>
          <Link className="link-text self-start text-sm" to={customerOrdersPath(userId)}>
            {t('adminUsers.orders.all', { count: orders.data.page.totalElements })}
          </Link>
        </>
      )}
    </Panel>
  );
}
