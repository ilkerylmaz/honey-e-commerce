import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Breadcrumb } from '@/shared/ui/breadcrumb';
import { CART_PATH } from '../lib/paths';
import { CheckoutSteps } from './CheckoutSteps';

/** The narrow column the result is shown in. Read out when the result changes. */
export function ResultFrame({ paid = false, children }: { paid?: boolean; children: ReactNode }) {
  const { t } = useTranslation();
  return (
    <div className="flex flex-col gap-6">
      <title>{`${t('checkout.result.title')} · ${t('app.name')}`}</title>
      <Breadcrumb
        items={[
          { label: t('pages.cart.title'), to: CART_PATH },
          { label: t('checkout.result.title') },
        ]}
      />
      <div className="mx-auto flex w-full max-w-[47.5rem] flex-col gap-4">
        <CheckoutSteps current={paid ? 4 : 3} />
        <div aria-live="polite">{children}</div>
      </div>
    </div>
  );
}
