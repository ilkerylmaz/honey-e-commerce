import { useTranslation } from 'react-i18next';
import { AdminPage, Panel, PanelTitle } from '@/shared/admin/AdminPage';
import { useAdminGetDashboard } from '@/shared/api/generated/endpoints/admin-dashboard/admin-dashboard';
import type { DashboardResponse } from '@/shared/api/generated/model';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { isZero } from '@/shared/lib/money';
import { LoadError } from '@/shared/ui/load-error';
import { Skeleton } from '@/shared/ui/skeleton';
import { Attention } from '../components/Attention';
import { LowStock } from '../components/LowStock';
import { Periods } from '../components/Periods';
import { RecentOrders } from '../components/RecentOrders';
import { RevenueChart } from '../components/RevenueChart';
import { StatusCounts } from '../components/StatusCounts';
import { TopVariants } from '../components/TopVariants';

/** `/admin` (spec F5 §5.6, §9): what waits for an admin, the sales, and what runs out. */
export function DashboardPage() {
  const { t } = useTranslation();
  const dashboard = useAdminGetDashboard({ query: { refetchOnMount: 'always' } });

  return (
    <AdminPage title={t('adminDashboard.title')} lead={t('adminDashboard.lead')}>
      {dashboard.isPending ? (
        <div className="flex flex-col gap-6" role="status" aria-label={t('common.loading')}>
          <Skeleton className="h-24 w-full rounded-card" />
          <Skeleton className="h-32 w-full rounded-card" />
          <Skeleton className="h-80 w-full rounded-card" />
        </div>
      ) : dashboard.isError ? (
        <LoadError
          title={t('adminDashboard.loadFailed')}
          error={dashboard.error}
          onRetry={() => void dashboard.refetch()}
        />
      ) : (
        <Figures dashboard={dashboard.data} />
      )}
    </AdminPage>
  );
}

function Figures({ dashboard }: { dashboard: DashboardResponse }) {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  const may = (permission: string) => profile?.permissions.includes(permission) ?? false;

  return (
    <>
      <Attention attention={dashboard.attention} linked={may('order:manage')} />
      <Periods periods={dashboard.periods} />
      <Panel aria-labelledby="dashboard-revenue">
        <PanelTitle id="dashboard-revenue">{t('adminDashboard.revenue.title')}</PanelTitle>
        {dashboard.dailyRevenue.every((day) => isZero(day.revenue)) ? (
          <p className="text-sm text-muted-foreground">{t('adminDashboard.revenue.empty')}</p>
        ) : (
          <RevenueChart days={dashboard.dailyRevenue} />
        )}
      </Panel>
      <div className="grid items-start gap-6 xl:grid-cols-2">
        {/* Two stacks rather than rows: the lists differ in length. */}
        <div className="flex min-w-0 flex-col gap-6">
          <TopVariants variants={dashboard.topVariants} />
          <RecentOrders orders={dashboard.recentOrders} linked={may('order:manage')} />
        </div>
        <div className="flex min-w-0 flex-col gap-6">
          <LowStock lowStock={dashboard.lowStock} linked={may('catalog:write')} />
          <StatusCounts counts={dashboard.statusCounts} />
        </div>
      </div>
    </>
  );
}
