import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Breadcrumb } from '@/shared/ui/breadcrumb';
import { Skeleton } from '@/shared/ui/skeleton';
import { CART_PATH } from '../lib/paths';
import { CheckoutSteps } from './CheckoutSteps';

type CheckoutPageProps = {
  step: 1 | 2 | 3;
  title: string;
  /** Across the whole width, above the two columns. */
  notice?: ReactNode;
  children: ReactNode;
};

/** The frame of the three steps: where you are, the heading and the step indicator. */
export function CheckoutPage({ step, title, notice, children }: CheckoutPageProps) {
  const { t } = useTranslation();
  const name = t(`checkout.steps.${(['address', 'summary', 'payment'] as const)[step - 1]!}`);

  return (
    <div className="flex flex-col gap-6">
      <title>{`${title} · ${t('app.name')}`}</title>
      <Breadcrumb items={[{ label: t('pages.cart.title'), to: CART_PATH }, { label: name }]} />
      <p className="eyebrow">{t('checkout.eyebrow', { step })}</p>
      <h1 className="text-section text-ink lg:text-page">{title}</h1>
      <CheckoutSteps current={step} />
      {notice}
      {children}
    </div>
  );
}

/** The steps' content beside the order summary; one below the other on narrow screens. */
export function CheckoutColumns({ main, side }: { main: ReactNode; side: ReactNode }) {
  return (
    <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_26.25rem]">
      <div className="flex min-w-0 flex-col gap-6">{main}</div>
      <div className="flex min-w-0 flex-col items-start gap-3">{side}</div>
    </div>
  );
}

export function CheckoutSkeleton() {
  const { t } = useTranslation();
  return (
    <div aria-busy="true">
      <span className="sr-only">{t('common.loading')}</span>
      <CheckoutColumns
        main={<Skeleton className="h-80 rounded-card" />}
        side={<Skeleton className="h-72 w-full rounded-card" />}
      />
    </div>
  );
}
