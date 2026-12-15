import type { TFunction } from 'i18next';
import type { CartNoticeResponse } from '@/shared/api/generated/model';

/** "Kestane Balı artık satışta değil, …" (spec F3 §9 "Bildirimler"). */
export function cartNoticeText(
  { code, productName, quantity }: Omit<CartNoticeResponse, 'variantId'>,
  t: TFunction,
): string {
  return t(`cart.notices.${code}`, {
    name: productName ?? t('cart.notices.unknownProduct'),
    quantity,
  });
}
