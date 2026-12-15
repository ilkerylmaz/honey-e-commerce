import { useTranslation } from 'react-i18next';
import { discountPercent, formatPrice } from '@/shared/lib/money';
import { cn } from '@/shared/lib/utils';
import { Badge } from '@/shared/ui/badge';

type PriceTagProps = {
  price: string;
  compareAtPrice?: string | null;
  /** Prefixes the price with "En düşük", for a product whose variants cost differently. */
  from?: boolean;
  size?: 'card' | 'detail';
  className?: string;
};

/**
 * A price with, when there is an older higher price, the struck-through old price and the
 * discount badge (spec F2 §3 "Fiyat"). Display only: no arithmetic beyond the badge's percentage.
 */
export function PriceTag({
  price,
  compareAtPrice,
  from = false,
  size = 'card',
  className,
}: PriceTagProps) {
  const { t } = useTranslation();
  const percent = discountPercent(price, compareAtPrice);

  return (
    <div className={cn('flex flex-wrap items-baseline gap-x-2 gap-y-1', className)}>
      <p
        className={cn(
          'font-semibold text-ink',
          size === 'detail' ? 'text-[1.75rem] leading-tight' : 'text-[1.1875rem] leading-normal',
        )}
      >
        {from && (
          <span className="mr-1.5 text-sm font-normal text-muted-foreground">
            {t('catalog.price.from')}
          </span>
        )}
        {formatPrice(price)}
      </p>
      {percent !== null && compareAtPrice && (
        <>
          <p className="text-sm text-muted-foreground">
            <span className="sr-only">{t('catalog.price.old')} </span>
            <s>{formatPrice(compareAtPrice)}</s>
          </p>
          <Badge className="h-6 rounded-full bg-danger px-2.5 text-xs font-semibold text-white">
            {t('catalog.price.discount', { percent })}
          </Badge>
        </>
      )}
    </div>
  );
}
