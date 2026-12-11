import { ArrowRight, Minus, Plus } from 'lucide-react';
import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/shared/ui/button';

type PurchaseControlsProps = {
  /** The selected variant is out of stock: it can never go to the cart. */
  soldOut: boolean;
  /** `false` until the cart exists (F3); the note then says the cart is coming. */
  cartEnabled: boolean;
  onAddToCart?: () => void;
};

/**
 * Quantity and "Sepete ekle" (Figma). The button works only when the cart is enabled and the
 * selected variant is in stock (spec F2 §9 "Detay", §13); the note below says why it does not.
 */
export function PurchaseControls({ soldOut, cartEnabled, onAddToCart }: PurchaseControlsProps) {
  const { t } = useTranslation();
  const noteId = useId();
  const available = cartEnabled && !soldOut;
  const note = soldOut
    ? t('catalog.product.soldOutNote')
    : cartEnabled
      ? undefined
      : t('catalog.product.cartSoon');

  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center gap-3">
        <div
          role="group"
          aria-label={t('catalog.product.quantity')}
          className="inline-flex h-12 items-center rounded-control border border-line bg-surface"
        >
          <Button
            variant="ghost"
            size="icon"
            className="h-full w-11"
            disabled={!available}
            aria-label={t('catalog.product.decrease')}
          >
            <Minus aria-hidden="true" />
          </Button>
          <span className="w-8 text-center text-control font-semibold text-ink">1</span>
          <Button
            variant="ghost"
            size="icon"
            className="h-full w-11"
            disabled={!available}
            aria-label={t('catalog.product.increase')}
          >
            <Plus aria-hidden="true" />
          </Button>
        </div>
        <Button
          size="lg"
          className="flex-1 sm:flex-none"
          disabled={!available}
          aria-describedby={note ? noteId : undefined}
          onClick={onAddToCart}
        >
          {t('catalog.product.addToCart')}
          <ArrowRight aria-hidden="true" />
        </Button>
      </div>
      {note && (
        <p id={noteId} className="text-sm text-muted-foreground">
          {note}
        </p>
      )}
    </div>
  );
}
