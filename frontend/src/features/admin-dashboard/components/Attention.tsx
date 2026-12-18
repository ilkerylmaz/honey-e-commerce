import { type LucideIcon, Package, TriangleAlert, Truck } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import type { DashboardAttentionResponse } from '@/shared/api/generated/model';
import { cn } from '@/shared/lib/utils';
import { OPEN_REFUNDS_PATH, ordersWithStatusPath } from '@/shared/order/paths';

type AttentionProps = {
  attention: DashboardAttentionResponse;
  /** Whether this admin may open the orders. */
  linked: boolean;
};

/** What waits for an admin. Each entry leads to the list with exactly these orders. */
export function Attention({ attention, linked }: AttentionProps) {
  const { t } = useTranslation();
  const entries: { key: keyof DashboardAttentionResponse; icon: LucideIcon; to: string }[] = [
    { key: 'toPrepare', icon: Package, to: ordersWithStatusPath('PAID') },
    { key: 'toShip', icon: Truck, to: ordersWithStatusPath('PREPARING') },
    { key: 'openRefunds', icon: TriangleAlert, to: OPEN_REFUNDS_PATH },
  ];

  return (
    <section aria-labelledby="dashboard-attention" className="flex flex-col gap-3">
      <h2 id="dashboard-attention" className="font-sans text-lg font-semibold text-ink">
        {t('adminDashboard.attention.title')}
      </h2>
      <ul className="grid gap-3 sm:grid-cols-3">
        {entries.map(({ key, icon: Icon, to }) => {
          const count = attention[key];
          const alarming = key === 'openRefunds' && count > 0;
          const label = t(`adminDashboard.attention.${key}`);
          return (
            <li
              key={key}
              className={cn(
                'relative flex items-center gap-3 rounded-card border border-line bg-surface px-5 py-4',
                alarming && 'border-danger bg-danger/10',
              )}
            >
              <Icon
                aria-hidden="true"
                className={cn('size-5 shrink-0 text-link', alarming && 'text-danger')}
              />
              <p className="flex min-w-0 flex-col">
                <span className="text-2xl font-semibold text-ink">{count}</span>
                {linked ? (
                  // The whole card is the link.
                  <Link className="link-text text-sm after:absolute after:inset-0" to={to}>
                    {label}
                  </Link>
                ) : (
                  <span className="text-sm text-muted-foreground">{label}</span>
                )}
              </p>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
