import { useTranslation } from 'react-i18next';
import { Panel, PanelTitle } from '@/shared/admin/AdminPage';
import type { TopVariantResponse } from '@/shared/api/generated/model';
import { formatPrice } from '@/shared/lib/money';
import { variantLabel } from '@/shared/lib/variant-label';

/** The best sellers of the last 30 days, by pieces. */
export function TopVariants({ variants }: { variants: TopVariantResponse[] }) {
  const { t } = useTranslation();

  return (
    <Panel aria-labelledby="dashboard-top">
      <div className="flex flex-col gap-1">
        <PanelTitle id="dashboard-top">{t('adminDashboard.top.title')}</PanelTitle>
        <p className="text-sm text-muted-foreground">{t('adminDashboard.top.hint')}</p>
      </div>
      {variants.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t('adminDashboard.top.empty')}</p>
      ) : (
        <ol aria-labelledby="dashboard-top" className="flex flex-col divide-y divide-line">
          {variants.map((variant) => (
            <li
              key={variant.variantId}
              className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-4 gap-y-0.5 py-3 text-sm first:pt-0 last:pb-0"
            >
              <p className="font-semibold break-words text-ink">{variant.productName}</p>
              <p className="text-right font-semibold whitespace-nowrap text-ink">
                {t('adminDashboard.pieces', { count: variant.quantity })}
              </p>
              <p className="text-muted-foreground">{variantLabel(variant, t)}</p>
              <p className="text-right whitespace-nowrap text-muted-foreground">
                {formatPrice(variant.revenue)}
              </p>
            </li>
          ))}
        </ol>
      )}
    </Panel>
  );
}
