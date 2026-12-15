import { ArrowLeft, ArrowRight } from 'lucide-react';
import { useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useCart } from '@/shared/cart/use-cart';
import { Breadcrumb } from '@/shared/ui/breadcrumb';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { Skeleton } from '@/shared/ui/skeleton';
import { CartLineItem } from '../components/CartLineItem';
import { CartNotices } from '../components/CartNotices';
import { OrderSummary } from '../components/OrderSummary';

const columns = 'grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_26.25rem]';

/** `/sepet` (Figma "Sepet içeriği", spec F3 §9). */
export function CartPage() {
  const { t } = useTranslation();
  const { cart, isPending, error, retry } = useCart();
  const headingRef = useRef<HTMLHeadingElement>(null);

  return (
    <div className="flex flex-col gap-6">
      <title>{`${t('pages.cart.title')} · ${t('app.name')}`}</title>
      <Breadcrumb items={[{ label: t('nav.home'), to: '/' }, { label: t('pages.cart.title') }]} />
      <p className="eyebrow">{t('cart.eyebrow')}</p>
      <div>
        <h1
          ref={headingRef}
          tabIndex={-1}
          className="text-section text-ink outline-none lg:text-page"
        >
          {t('pages.cart.title')}
        </h1>
        <CartNotices />
      </div>

      {isPending ? (
        <div aria-busy="true" className={columns}>
          <span className="sr-only">{t('common.loading')}</span>
          <Skeleton className="h-80 rounded-card" />
          <Skeleton className="h-72 rounded-card" />
        </div>
      ) : error ? (
        <LoadError title={t('cart.loadFailed')} error={error} onRetry={retry} />
      ) : !cart || cart.lines.length === 0 ? (
        <section className="flex flex-col items-start gap-3 rounded-card border border-line bg-surface p-6">
          <h2 className="font-sans text-[1.375rem] leading-normal font-semibold text-ink">
            {t('cart.empty.title')}
          </h2>
          <p className="text-body text-muted-foreground">{t('cart.empty.text')}</p>
          <Button asChild size="lg" className="mt-1">
            <Link to="/">
              {t('cart.empty.action')}
              <ArrowRight aria-hidden="true" data-icon="inline-end" />
            </Link>
          </Button>
        </section>
      ) : (
        <div className={columns}>
          <section
            aria-labelledby="cart-items"
            className="min-w-0 rounded-card border border-line bg-surface p-5 md:p-6"
          >
            <h2
              id="cart-items"
              className="pb-4 font-sans text-[1.375rem] leading-normal font-semibold text-ink"
            >
              {t('cart.itemsHeading', { count: cart.lines.length })}
            </h2>
            <ul className="divide-y divide-line border-y border-line">
              {cart.lines.map((line) => (
                <CartLineItem
                  key={line.variantId}
                  line={line}
                  onRemoved={() => headingRef.current?.focus()}
                />
              ))}
            </ul>
            <Button asChild variant="outline" size="lg" className="mt-4 border-line">
              <Link to="/">
                <ArrowLeft aria-hidden="true" data-icon="inline-start" />
                {t('cart.continueShopping')}
              </Link>
            </Button>
          </section>
          <OrderSummary summary={cart.summary} />
        </div>
      )}
    </div>
  );
}
