import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Panel, PanelTitle } from '@/shared/admin/AdminPage';
import type { RecentOrderResponse } from '@/shared/api/generated/model';
import { formatDateTime } from '@/shared/lib/date';
import { formatPrice } from '@/shared/lib/money';
import { OrderStatusBadge } from '@/shared/order/OrderStatusBadge';
import { ADMIN_ORDERS_PATH, adminOrderPath } from '@/shared/order/paths';

type RecentOrdersProps = {
  orders: RecentOrderResponse[];
  /** Whether this admin may open the orders. */
  linked: boolean;
};

/** The newest orders, without their customers. */
export function RecentOrders({ orders, linked }: RecentOrdersProps) {
  const { t } = useTranslation();

  return (
    <Panel aria-labelledby="dashboard-recent">
      <PanelTitle id="dashboard-recent">{t('adminDashboard.recent.title')}</PanelTitle>
      {orders.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t('adminDashboard.recent.empty')}</p>
      ) : (
        <>
          <ul aria-labelledby="dashboard-recent" className="flex flex-col divide-y divide-line">
            {orders.map((order) => (
              <li
                key={order.number}
                className="grid grid-cols-[1fr_auto] items-center gap-x-4 gap-y-2 py-3 text-sm first:pt-0 last:pb-0"
              >
                {linked ? (
                  <Link
                    className="link-text justify-self-start break-words"
                    to={adminOrderPath(order.number)}
                  >
                    #{order.number}
                  </Link>
                ) : (
                  <p className="font-semibold break-words text-ink">#{order.number}</p>
                )}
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
          {linked && (
            <Link className="link-text self-start text-sm" to={ADMIN_ORDERS_PATH}>
              {t('adminDashboard.recent.all')}
            </Link>
          )}
        </>
      )}
    </Panel>
  );
}
