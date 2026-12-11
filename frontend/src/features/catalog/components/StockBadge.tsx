import { useTranslation } from 'react-i18next';
import type { StockStatus } from '@/shared/api/generated/model';
import { cn } from '@/shared/lib/utils';
import { Badge } from '@/shared/ui/badge';

/** "Tükendi" or "Son birkaç adet"; nothing while in stock (spec F2 §9 "Kart"). */
export function StockBadge({ status, className }: { status: StockStatus; className?: string }) {
  const { t } = useTranslation();
  if (status === 'IN_STOCK') {
    return null;
  }
  return (
    <Badge
      className={cn(
        'h-6 rounded-full px-2.5 text-xs font-semibold',
        status === 'OUT_OF_STOCK' ? 'bg-ink text-paper' : 'bg-honey text-ink',
        className,
      )}
    >
      {t(`product.stockStatus.${status}`)}
    </Badge>
  );
}
