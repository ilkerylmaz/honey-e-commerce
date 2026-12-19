import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import type { CartLineResponse, OrderItemResponse } from '@/shared/api/generated/model';
import { mediaUrl } from '@/shared/lib/media-url';
import { formatPrice } from '@/shared/lib/money';
import { cn } from '@/shared/lib/utils';
import { variantLabel } from '@/shared/lib/variant-label';
import { ImagePlaceholder } from '@/shared/product/ImagePlaceholder';

/** What a cart line and an order item have in common. */
export type OrderLine = Pick<
  CartLineResponse & OrderItemResponse,
  | 'productName'
  | 'productSlug'
  | 'coverImage'
  | 'weightGrams'
  | 'volumeMl'
  | 'packaging'
  | 'originRegion'
  | 'quantity'
  | 'lineTotal'
> & {
  /** Only admins need it, to pack the right one. */
  sku?: string;
};

type OrderLinesProps = {
  lines: OrderLine[];
  /** `sm` beside the totals, `md` in a card of its own with rules between the lines. */
  size?: 'sm' | 'md';
};

/** The products of an order, or of the cart about to become one. Read only. */
export function OrderLines({ lines, size = 'sm' }: OrderLinesProps) {
  const { t } = useTranslation();
  const large = size === 'md';

  return (
    <ul
      className={cn('flex flex-col', large ? 'divide-y divide-line border-t border-line' : 'gap-4')}
    >
      {lines.map((line, index) => {
        const cover = mediaUrl(line.coverImage?.url);
        const details = [
          line.originRegion,
          variantLabel(line, t),
          t('checkout.summary.quantity', { count: line.quantity }),
        ]
          .filter(Boolean)
          .join(' · ');
        return (
          // An order has no line ids, and its lines never change places.
          <li key={index} className={cn('flex items-center gap-3.5', large && 'py-5 last:pb-0')}>
            <div
              className={cn(
                'shrink-0 overflow-hidden rounded-control bg-cream',
                large ? 'size-18' : 'size-14',
              )}
            >
              {cover ? (
                <img
                  src={cover}
                  alt={line.coverImage?.altText ?? ''}
                  width={72}
                  height={72}
                  loading="lazy"
                  className="size-full object-cover"
                />
              ) : (
                <ImagePlaceholder />
              )}
            </div>
            <div className="flex min-w-0 flex-1 flex-col gap-0.5">
              <Link
                to={`/urun/${line.productSlug}`}
                className={cn(
                  'font-semibold break-words text-link hover:underline hover:underline-offset-4',
                  large ? 'text-body' : 'text-control',
                )}
              >
                {line.productName}
              </Link>
              <p className="text-sm text-muted-foreground">{details}</p>
              {line.sku && (
                <p className="text-sm break-all text-muted-foreground">
                  {t('order.sku', { sku: line.sku })}
                </p>
              )}
            </div>
            <p
              className={cn(
                'font-semibold whitespace-nowrap text-ink',
                large ? 'text-body' : 'text-control',
              )}
            >
              {formatPrice(line.lineTotal)}
            </p>
          </li>
        );
      })}
    </ul>
  );
}
