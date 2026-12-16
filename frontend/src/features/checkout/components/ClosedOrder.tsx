import { Clock, Info, RefreshCw, ShoppingBag } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import type { OrderResponse } from '@/shared/api/generated/model';
import { Button } from '@/shared/ui/button';
import { ADDRESS_PATH, CART_PATH } from '../lib/paths';
import { ResultCard, ResultDetails, ResultPoint } from './ResultCard';

/** Closed without a payment: says first of all that nothing was charged (Figma "Süre doldu"). */
export function ClosedOrder({ order }: { order: OrderResponse }) {
  const { t } = useTranslation();
  const kind = order.status === 'CANCELLED' ? 'cancelled' : 'expired';

  return (
    <ResultCard
      icon={Clock}
      tone="neutral"
      orderNumber={order.number}
      title={t(`checkout.result.${kind}Title`)}
      text={t(`checkout.result.${kind}Text`)}
      actions={
        <>
          <Button asChild size="lg">
            <Link to={ADDRESS_PATH}>
              <RefreshCw aria-hidden="true" data-icon="inline-start" />
              {t('checkout.result.restart')}
            </Link>
          </Button>
          <Button asChild variant="outline" size="lg">
            <Link to={CART_PATH}>
              <ShoppingBag aria-hidden="true" data-icon="inline-start" />
              {t('checkout.backToCart')}
            </Link>
          </Button>
        </>
      }
    >
      <ResultDetails>
        <ResultPoint title={t('checkout.result.notCharged')} />
        <ResultPoint
          title={t('checkout.result.cartKept')}
          text={t('checkout.result.cartKeptText')}
        />
        <ResultPoint
          state="info"
          icon={Info}
          title={t('checkout.result.recheck')}
          text={t('checkout.result.recheckText')}
        />
      </ResultDetails>
    </ResultCard>
  );
}
