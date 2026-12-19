import { ArrowRight } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import type { ProductSummaryResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { useAddToCart } from '@/shared/cart/cart-actions';
import { useCartUiStore } from '@/shared/cart/cart-ui-store';
import { cn } from '@/shared/lib/utils';
import { Button } from '@/shared/ui/button';
import { showToast } from '@/shared/ui/toast-store';

/**
 * The card's lower right corner (spec F3 §3): adds the only variant to the cart, or looks like the
 * way to the product page, where the card's link goes anyway.
 */
export function CardAction({ product }: { product: ProductSummaryResponse }) {
  const { t } = useTranslation();
  const failureMessage = useFailureMessage();
  const openDrawer = useCartUiStore((state) => state.openDrawer);
  const add = useAddToCart();
  const soldOut = product.stockStatus === 'OUT_OF_STOCK';
  const variantId = product.singleVariantId;

  if (soldOut || !variantId) {
    // Part of the card's link, and the stock badge has said "Tükendi" already.
    return (
      <span
        aria-hidden="true"
        className={cn(
          'shrink-0 rounded-control bg-cream px-4 py-3 text-control font-semibold',
          soldOut ? 'text-muted-foreground' : 'text-ink',
        )}
      >
        {soldOut ? t('product.stockStatus.OUT_OF_STOCK') : t('product.card.seeOptions')}
      </span>
    );
  }
  return (
    <Button
      size="lg"
      // Above the link that covers the card.
      className="relative z-[1] px-4"
      aria-label={t('product.card.addNamed', { name: product.name })}
      onClick={() => {
        if (!add.isPending) {
          add.mutate(
            { variantId, quantity: 1 },
            {
              onSuccess: openDrawer,
              onError: (error) => showToast({ tone: 'error', title: failureMessage(error) }),
            },
          );
        }
      }}
    >
      {t('cart.add')}
      <ArrowRight aria-hidden="true" />
    </Button>
  );
}
