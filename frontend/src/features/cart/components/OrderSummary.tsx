import { ArrowRight } from 'lucide-react';
import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import type { CartSummaryResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { loginPathFor } from '@/shared/auth/next-path';
import { formatPrice, isZero } from '@/shared/lib/money';
import { Button } from '@/shared/ui/button';
import { FreeShippingProgress } from './FreeShippingProgress';

/** "Sipariş özeti" (Figma). All amounts come from the backend. */
export function OrderSummary({ summary }: { summary: CartSummaryResponse }) {
  const { t } = useTranslation();
  const signedIn = useAuthStore((state) => state.status === 'authenticated');
  const headingId = useId();
  const noteId = useId();
  const free = isZero(summary.shippingFee) && isZero(summary.freeShippingRemaining);
  const rows = [
    { label: t('cart.summary.subtotal'), value: formatPrice(summary.subtotal) },
    {
      label: t('cart.summary.shipping'),
      value: free ? t('cart.summary.shippingFree') : formatPrice(summary.shippingFee),
    },
  ];

  return (
    <section
      aria-labelledby={headingId}
      className="flex flex-col gap-4 rounded-card border border-line bg-cream p-5 md:p-6"
    >
      <h2 id={headingId} className="text-[2.125rem] leading-[1.06] tracking-[-0.03em] text-ink">
        {t('cart.summary.title')}
      </h2>
      <dl className="flex flex-col gap-4 text-control">
        {rows.map((row) => (
          <div key={row.label} className="flex items-center justify-between gap-4">
            <dt className="text-muted-foreground">{row.label}</dt>
            <dd className="font-semibold text-ink">{row.value}</dd>
          </div>
        ))}
        <div className="flex items-center justify-between gap-4 border-t border-line pt-4 font-semibold text-ink">
          <dt className="text-[1.125rem]">{t('cart.summary.total')}</dt>
          <dd className="text-[1.375rem]">{formatPrice(summary.total)}</dd>
        </div>
      </dl>
      <FreeShippingProgress summary={summary} />
      {signedIn ? (
        <>
          {/* Checkout arrives in phase 4 (spec F3 §3 "Ödemeye geç"). */}
          <Button size="lg" disabled aria-describedby={noteId}>
            {t('cart.checkout')}
          </Button>
          <p id={noteId} className="text-sm text-muted-foreground">
            {t('cart.checkoutSoon')}
          </p>
        </>
      ) : (
        <Button asChild size="lg">
          <Link to={loginPathFor('/sepet')}>
            {t('cart.signInToContinue')}
            <ArrowRight aria-hidden="true" data-icon="inline-end" />
          </Link>
        </Button>
      )}
    </section>
  );
}
