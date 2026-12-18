import { useTranslation } from 'react-i18next';
import { Panel, PanelTitle } from '@/shared/admin/AdminPage';
import type { DashboardPeriodsResponse } from '@/shared/api/generated/model';
import { formatPrice } from '@/shared/lib/money';

const PERIODS = ['today', 'last7Days', 'last30Days'] as const;

/** Revenue, orders and the average order of today, the last 7 and the last 30 days. */
export function Periods({ periods }: { periods: DashboardPeriodsResponse }) {
  const { t } = useTranslation();

  return (
    <Panel aria-labelledby="dashboard-periods">
      <PanelTitle id="dashboard-periods">{t('adminDashboard.periods.title')}</PanelTitle>
      <ul
        aria-labelledby="dashboard-periods"
        className="grid gap-5 max-sm:divide-y max-sm:divide-line sm:grid-cols-3"
      >
        {PERIODS.map((name) => {
          const { revenue, orderCount, averageOrder } = periods[name];
          return (
            <li key={name} className="flex min-w-0 flex-col gap-1 max-sm:not-last:pb-5">
              <p className="text-sm text-muted-foreground">{t(`adminDashboard.periods.${name}`)}</p>
              <p className="text-[1.75rem] leading-tight font-semibold break-words text-ink">
                {formatPrice(revenue)}
              </p>
              <p className="text-sm text-ink">
                {t('adminDashboard.orders', { count: orderCount })}
                {averageOrder != null &&
                  ` · ${t('adminDashboard.periods.average', { amount: formatPrice(averageOrder) })}`}
              </p>
            </li>
          );
        })}
      </ul>
      <p className="text-sm text-muted-foreground">{t('adminDashboard.periods.hint')}</p>
    </Panel>
  );
}
