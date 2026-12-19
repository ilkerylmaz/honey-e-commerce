import { useTranslation } from 'react-i18next';
import { useGetShipping } from '@/shared/api/generated/endpoints/shipping/shipping';
import { formatPriceBrief, isZero } from '@/shared/lib/money';

/**
 * Which orders are shipped for free, for the storefront's texts: "₺750 ve üzeri siparişlerde" or
 * "Tüm siparişlerde". Null as long as it is not known; the texts then stay away (spec F5 §9).
 */
export function useFreeShipping() {
  const { t } = useTranslation();
  const { data, isPending } = useGetShipping();

  const orders = !data
    ? null
    : isZero(data.freeThreshold) || isZero(data.flatFee)
      ? t('shipping.allOrders')
      : t('shipping.ordersFrom', { amount: formatPriceBrief(data.freeThreshold) });
  return { orders, isPending };
}
