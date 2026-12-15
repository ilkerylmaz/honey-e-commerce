import { ArrowRight } from 'lucide-react';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { useAddToCart } from '@/shared/cart/cart-actions';
import { useCartUiStore } from '@/shared/cart/cart-ui-store';
import { QuantityStepper } from '@/shared/cart/QuantityStepper';
import { Button } from '@/shared/ui/button';

type PurchaseControlsProps = {
  variantId: string;
  /** The selected variant is out of stock: it can never go to the cart. */
  soldOut: boolean;
};

/**
 * Quantity and "Sepete ekle" (Figma). Adding opens the cart drawer; a refusal, e.g. because the
 * last piece was just sold, is explained below the button (spec F3 §9 "Ürün detayı").
 */
export function PurchaseControls({ variantId, soldOut }: PurchaseControlsProps) {
  const { t } = useTranslation();
  const failureMessage = useFailureMessage();
  const noteId = useId();
  const [quantity, setQuantity] = useState(1);
  const openDrawer = useCartUiStore((state) => state.openDrawer);
  const add = useAddToCart();
  // A refusal of one variant says nothing about the next.
  const error = add.variables?.variantId === variantId ? add.error : null;

  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center gap-3">
        <QuantityStepper
          value={quantity}
          onChange={setQuantity}
          disabled={soldOut}
          label={t('cart.quantity.label')}
        />
        <Button
          size="lg"
          className="flex-1 sm:flex-none"
          disabled={soldOut}
          aria-describedby={soldOut ? noteId : undefined}
          onClick={() => {
            // Not `disabled` while adding: the drawer gives the focus back to this button.
            if (!add.isPending) {
              add.mutate(
                { variantId, quantity },
                {
                  onSuccess: () => {
                    setQuantity(1);
                    openDrawer();
                  },
                },
              );
            }
          }}
        >
          {t('cart.add')}
          <ArrowRight aria-hidden="true" />
        </Button>
      </div>
      {soldOut && (
        <p id={noteId} className="text-sm text-muted-foreground">
          {t('catalog.product.soldOutNote')}
        </p>
      )}
      {error && (
        <p role="alert" className="text-sm text-danger">
          {failureMessage(error)}
        </p>
      )}
    </div>
  );
}
