import type { CartResponse } from '@/shared/api/generated/model';

/** What the order will have: a sold-out line stays in the cart (spec F4 §3). */
export const orderableLines = (cart: CartResponse) =>
  cart.lines.filter((line) => line.stockStatus !== 'OUT_OF_STOCK');
