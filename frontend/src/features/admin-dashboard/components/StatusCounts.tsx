import { useTranslation } from 'react-i18next';
import { Panel, PanelTitle } from '@/shared/admin/AdminPage';
import type { OrderStatusCountResponse } from '@/shared/api/generated/model';
import { OrderStatusBadge } from '@/shared/order/OrderStatusBadge';

/** The orders of the last 30 days by state. The bars only repeat the numbers beside them. */
export function StatusCounts({ counts }: { counts: OrderStatusCountResponse[] }) {
  const { t } = useTranslation();
  const most = Math.max(1, ...counts.map(({ count }) => count));

  return (
    <Panel aria-labelledby="dashboard-statuses">
      <div className="flex flex-col gap-1">
        <PanelTitle id="dashboard-statuses">{t('adminDashboard.statuses.title')}</PanelTitle>
        <p className="text-sm text-muted-foreground">{t('adminDashboard.statuses.hint')}</p>
      </div>
      <ul aria-labelledby="dashboard-statuses" className="flex flex-col gap-3">
        {counts.map(({ status, count }) => (
          <li
            key={status}
            className="grid grid-cols-[8.5rem_minmax(0,1fr)_auto] items-center gap-3 text-sm"
          >
            <OrderStatusBadge status={status} />
            <span aria-hidden="true" className="h-2">
              {count > 0 && (
                <span
                  className="block h-full min-w-1 rounded-r-[4px] bg-link"
                  style={{ width: `${(count / most) * 100}%` }}
                />
              )}
            </span>
            <span className="text-right font-semibold text-ink tabular-nums">{count}</span>
          </li>
        ))}
      </ul>
    </Panel>
  );
}
