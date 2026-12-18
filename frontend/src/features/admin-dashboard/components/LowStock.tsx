import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Panel, PanelTitle } from '@/shared/admin/AdminPage';
import { adminProductPath } from '@/shared/admin/paths';
import type { LowStockResponse } from '@/shared/api/generated/model';
import { cn } from '@/shared/lib/utils';
import { variantLabel } from '@/shared/lib/variant-label';

type LowStockProps = {
  lowStock: LowStockResponse;
  /** Whether this admin may open the products. */
  linked: boolean;
};

/** The variants on sale that run out, the emptiest first. */
export function LowStock({ lowStock: { total, variants }, linked }: LowStockProps) {
  const { t } = useTranslation();

  return (
    <Panel aria-labelledby="dashboard-stock">
      <div className="flex flex-col gap-1">
        <PanelTitle id="dashboard-stock">{t('adminDashboard.stock.title')}</PanelTitle>
        {total > 0 && (
          <p className="text-sm text-muted-foreground">
            {total > variants.length
              ? t('adminDashboard.stock.some', { total, shown: variants.length })
              : t('adminDashboard.stock.all', { total })}
          </p>
        )}
      </div>
      {total === 0 ? (
        <p className="text-sm text-muted-foreground">{t('adminDashboard.stock.empty')}</p>
      ) : (
        <ul aria-labelledby="dashboard-stock" className="flex flex-col divide-y divide-line">
          {variants.map((variant) => (
            <li
              key={variant.variantId}
              className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-4 gap-y-0.5 py-3 text-sm first:pt-0 last:pb-0"
            >
              {linked ? (
                <Link
                  className="link-text justify-self-start break-words"
                  to={adminProductPath(variant.productId)}
                >
                  {variant.productName}
                </Link>
              ) : (
                <p className="font-semibold break-words text-ink">{variant.productName}</p>
              )}
              <p
                className={cn(
                  'text-right font-semibold whitespace-nowrap text-ink',
                  variant.stockQuantity === 0 && 'text-danger',
                )}
              >
                {variant.stockQuantity === 0
                  ? t('adminDashboard.stock.soldOut')
                  : t('adminDashboard.stock.left', { count: variant.stockQuantity })}
              </p>
              <p className="min-w-0 break-words text-muted-foreground">
                {[variantLabel(variant, t), variant.sku].filter(Boolean).join(' · ')}
              </p>
              <p className="text-right whitespace-nowrap text-muted-foreground">
                {t('adminDashboard.stock.threshold', { count: variant.lowStockThreshold })}
              </p>
            </li>
          ))}
        </ul>
      )}
    </Panel>
  );
}
