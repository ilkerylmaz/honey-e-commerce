import { ArrowRight, X } from 'lucide-react';
import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { useCartUiStore } from '@/shared/cart/cart-ui-store';
import { useCart } from '@/shared/cart/use-cart';
import { formatPrice } from '@/shared/lib/money';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { Sheet, SheetClose, SheetContent, SheetTitle } from '@/shared/ui/sheet';
import { Skeleton } from '@/shared/ui/skeleton';
import { CartLineItem } from './CartLineItem';
import { CartNotices } from './CartNotices';
import { FreeShippingProgress } from './FreeShippingProgress';

/**
 * The cart beside the page (spec F3 §9 "Yan çekmece"), opened by the header and by adding a
 * product. Every store page has it, so it also notices when the customer leaves a cart view.
 */
export function CartDrawer() {
  const { t } = useTranslation();
  const open = useCartUiStore((state) => state.drawerOpen);
  const leaveCart = useCartUiStore((state) => state.leaveCart);
  const { key } = useLocation();
  // Without a trigger Radix has no element to give the focus back to.
  const openedFrom = useRef<Element | null>(null);

  useEffect(() => leaveCart, [key, leaveCart]);

  return (
    <Sheet
      open={open}
      onOpenChange={(next) => {
        if (!next) {
          leaveCart();
        }
      }}
    >
      <SheetContent
        side="right"
        showCloseButton={false}
        aria-describedby={undefined}
        className="gap-0 bg-paper data-[side=right]:w-full data-[side=right]:sm:max-w-md"
        onOpenAutoFocus={() => {
          openedFrom.current = document.activeElement;
        }}
        onCloseAutoFocus={(event) => {
          event.preventDefault();
          if (openedFrom.current instanceof HTMLElement) {
            openedFrom.current.focus();
          }
        }}
      >
        <DrawerBody title={t('cart.drawer.title')} />
      </SheetContent>
    </Sheet>
  );
}

function DrawerBody({ title }: { title: string }) {
  const { t } = useTranslation();
  const { cart, isPending, error, retry } = useCart();
  const titleRef = useRef<HTMLHeadingElement>(null);
  const lines = cart?.lines ?? [];

  return (
    <>
      <div className="flex items-center justify-between gap-4 border-b border-line p-4 sm:px-6">
        <SheetTitle
          ref={titleRef}
          tabIndex={-1}
          className="font-heading text-[2rem] leading-tight font-normal text-ink outline-none"
        >
          {title}
        </SheetTitle>
        <SheetClose asChild>
          <Button
            variant="secondary"
            size="icon"
            className="size-11"
            aria-label={t('cart.drawer.close')}
          >
            <X aria-hidden="true" className="size-5" />
          </Button>
        </SheetClose>
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto px-4 sm:px-6">
        <CartNotices />
        {isPending ? (
          <div aria-busy="true" className="flex flex-col gap-4 py-4">
            <span className="sr-only">{t('common.loading')}</span>
            <Skeleton className="h-24 rounded-control" />
            <Skeleton className="h-24 rounded-control" />
          </div>
        ) : error ? (
          <div className="py-4">
            <LoadError title={t('cart.loadFailed')} error={error} onRetry={retry} />
          </div>
        ) : lines.length === 0 ? (
          <div className="flex flex-col items-start gap-3 py-4">
            <p className="text-body font-semibold text-ink">{t('cart.empty.title')}</p>
            <p className="text-body text-muted-foreground">{t('cart.empty.text')}</p>
            <SheetClose asChild>
              <Button variant="outline" size="lg">
                {t('cart.continueShopping')}
              </Button>
            </SheetClose>
          </div>
        ) : (
          <ul className="divide-y divide-line">
            {lines.map((line) => (
              <CartLineItem
                key={line.variantId}
                line={line}
                compact
                onRemoved={() => titleRef.current?.focus()}
              />
            ))}
          </ul>
        )}
      </div>

      {cart && lines.length > 0 && (
        <div className="flex flex-col gap-4 border-t border-line bg-cream p-4 sm:px-6">
          <FreeShippingProgress summary={cart.summary} />
          <p className="flex items-center justify-between gap-4 text-[1.125rem] font-semibold text-ink">
            <span>{t('cart.summary.subtotal')}</span>
            <span>{formatPrice(cart.summary.subtotal)}</span>
          </p>
          <Button asChild size="lg">
            <Link to="/sepet">
              {t('cart.drawer.goToCart')}
              <ArrowRight aria-hidden="true" data-icon="inline-end" />
            </Link>
          </Button>
        </div>
      )}
    </>
  );
}
