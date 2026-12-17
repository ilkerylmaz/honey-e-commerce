import type { TFunction } from 'i18next';

/** The names iyzico uses. */
const BRANDS: Record<string, 'VISA' | 'MASTERCARD' | 'TROY' | 'AMEX'> = {
  VISA: 'VISA',
  MASTER_CARD: 'MASTERCARD',
  TROY: 'TROY',
  AMERICAN_EXPRESS: 'AMEX',
};

/** `Visa •••• 0008`: the card an order was paid with. An unknown brand is shown as it came. */
export function cardLabel(t: TFunction, association: string | undefined, last4: string): string {
  const brand = association && BRANDS[association];
  return [brand ? t(`order.cardBrand.${brand}`) : association, `•••• ${last4}`]
    .filter(Boolean)
    .join(' ');
}
