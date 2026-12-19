import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import type { CartLineResponse } from '@/shared/api/generated/model';
import { useRemoveCartItem } from '@/shared/cart/cart-actions';
import { cartNoticeText } from '@/shared/cart/cart-notice-text';
import { QuantityStepper } from '@/shared/cart/QuantityStepper';
import { mediaUrl } from '@/shared/lib/media-url';
import { formatPrice } from '@/shared/lib/money';
import { cn } from '@/shared/lib/utils';
import { variantLabel } from '@/shared/lib/variant-label';
import { ImagePlaceholder } from '@/shared/product/ImagePlaceholder';
import { StockBadge } from '@/shared/product/StockBadge';
import { useLineQuantity } from './use-line-quantity';

type CartLineItemProps = {
  line: CartLineResponse;
  /** The drawer's narrow form: smaller picture, quantity and amount below the name. */
  compact?: boolean;
  /** The line is gone and its button with it: the view puts the focus somewhere sensible. */
  onRemoved: () => void;
};

/** One product in the cart (Figma "Sepetteki ürünler"). A sold-out one can only be removed. */
export function CartLineItem({ line, compact = false, onRemoved }: CartLineItemProps) {
  const { t } = useTranslation();
  const failureMessage = useFailureMessage();
  const quantity = useLineQuantity(line.variantId, line.quantity);
  const remove = useRemoveCartItem();
  const soldOut = line.stockStatus === 'OUT_OF_STOCK';
  const cover = mediaUrl(line.coverImage?.url);
  const details = [line.originRegion, variantLabel(line, t)].filter(Boolean).join(' · ');
  const error = remove.error ?? quantity.error;

  return (
    <li
      className={cn(
        'grid items-center gap-x-4 gap-y-3 py-4',
        compact
          ? 'grid-cols-[5rem_1fr]'
          : 'grid-cols-[5rem_1fr] sm:grid-cols-[7rem_1fr] lg:grid-cols-[7rem_1fr_auto_6.5rem]',
      )}
    >
      <div
        className={cn(
          'aspect-[112/95] overflow-hidden rounded-control border border-black/10 bg-cream',
          soldOut && 'opacity-50',
        )}
      >
        {cover ? (
          <img
            src={cover}
            alt={line.coverImage?.altText ?? ''}
            width={112}
            height={95}
            loading="lazy"
            className="size-full object-cover"
          />
        ) : (
          <ImagePlaceholder />
        )}
      </div>

      <div className="flex min-w-0 flex-col items-start gap-1">
        <Link
          to={`/urun/${line.productSlug}`}
          className="font-semibold break-words text-link hover:underline hover:underline-offset-4"
        >
          {line.productName}
        </Link>
        {details && <p className="text-sm text-muted-foreground">{details}</p>}
        {soldOut && (
          <>
            <StockBadge status={line.stockStatus} />
            <p className="text-sm text-muted-foreground">
              {cartNoticeText({ code: 'OUT_OF_STOCK', productName: line.productName }, t)}
            </p>
          </>
        )}
        <button
          type="button"
          className="link-text min-h-8 text-sm"
          aria-label={t('cart.removeItem', { name: line.productName })}
          onClick={() => {
            if (remove.isPending) {
              return;
            }
            quantity.cancel();
            // Not mutate's onSuccess: the line is unmounted by then, and it would not be called.
            remove.mutateAsync(line.variantId).then(onRemoved, () => {
              // Shown below from remove.error.
            });
          }}
        >
          {t('cart.remove')}
        </button>
      </div>

      <div
        className={cn(
          'col-span-full flex items-center justify-between gap-4 sm:col-span-1 sm:col-start-2',
          !compact && 'lg:contents',
        )}
      >
        <QuantityStepper
          value={quantity.value}
          onChange={quantity.change}
          disabled={soldOut}
          label={t('cart.quantity.labelFor', { name: line.productName })}
        />
        <p
          className={cn(
            'text-right text-[1.0625rem] font-semibold whitespace-nowrap',
            soldOut ? 'text-muted-foreground' : 'text-ink',
          )}
        >
          {formatPrice(line.lineTotal)}
        </p>
      </div>

      {error && (
        <p role="alert" className="col-span-full text-sm text-danger">
          {failureMessage(error)}
        </p>
      )}
    </li>
  );
}
