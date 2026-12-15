import { useTranslation } from 'react-i18next';
import type { CartSummaryResponse } from '@/shared/api/generated/model';
import { formatPrice, isZero, progressPercent } from '@/shared/lib/money';

/** "Ücretsiz kargoya ₺32,00 kaldı." with a bar; the backend says how much is missing. */
export function FreeShippingProgress({ summary }: { summary: CartSummaryResponse }) {
  const { t } = useTranslation();
  const { freeShippingRemaining: remaining, freeShippingThreshold: threshold } = summary;

  return (
    <div className="flex flex-col gap-2">
      <p className="text-sm text-muted-foreground">
        {isZero(remaining)
          ? t('cart.freeShipping.reached')
          : t('cart.freeShipping.remaining', { amount: formatPrice(remaining) })}
      </p>
      {/* The sentence above says the same. */}
      <div aria-hidden="true" className="h-2 overflow-hidden rounded-full bg-line">
        <div
          className="h-full rounded-full bg-forest transition-[width] duration-300"
          style={{ width: `${progressPercent(remaining, threshold)}%` }}
        />
      </div>
    </div>
  );
}
