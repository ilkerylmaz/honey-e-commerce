import { useTranslation } from 'react-i18next';
import { formatPrice, isZero } from '@/shared/lib/money';

type OrderTotalsProps = {
  subtotal: string;
  shippingFee: string;
  total: string;
};

/** Subtotal, shipping and total. All amounts come from the backend. */
export function OrderTotals({ subtotal, shippingFee, total }: OrderTotalsProps) {
  const { t } = useTranslation();
  const rows = [
    { label: t('cart.summary.subtotal'), value: formatPrice(subtotal) },
    {
      label: t('cart.summary.shipping'),
      value: isZero(shippingFee) ? t('cart.summary.shippingFree') : formatPrice(shippingFee),
    },
  ];

  return (
    <dl className="flex flex-col gap-4 text-control">
      {rows.map((row) => (
        <div key={row.label} className="flex items-center justify-between gap-4">
          <dt className="text-muted-foreground">{row.label}</dt>
          <dd className="font-semibold text-ink">{row.value}</dd>
        </div>
      ))}
      <div className="flex items-center justify-between gap-4 border-t border-line pt-4 text-ink">
        <dt>
          <span className="text-[1.125rem] font-semibold">{t('cart.summary.total')}</span>{' '}
          <span className="text-sm text-muted-foreground">{t('checkout.summary.taxIncluded')}</span>
        </dt>
        <dd className="text-[1.375rem] font-semibold">{formatPrice(total)}</dd>
      </div>
    </dl>
  );
}
