const tryFormat = new Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY' });

/**
 * Formats a money string from the API (ADR-0006: always a string such as `"349.90"`) for display,
 * e.g. `₺349,90`. Display only: the client never calculates with money.
 */
export function formatPrice(amount: string): string {
  return tryFormat.format(Number(amount));
}

const roundFormat = new Intl.NumberFormat('tr-TR', {
  style: 'currency',
  currency: 'TRY',
  maximumFractionDigits: 0,
});

const briefFormat = new Intl.NumberFormat('tr-TR', {
  style: 'currency',
  currency: 'TRY',
  trailingZeroDisplay: 'stripIfInteger',
});

/** A price inside a sentence, where `,00` only gets in the way: `₺750`, but `₺749,90`. */
export const formatPriceBrief = (amount: string): string => briefFormat.format(Number(amount));

const compactFormat = new Intl.NumberFormat('tr-TR', {
  style: 'currency',
  currency: 'TRY',
  notation: 'compact',
  maximumFractionDigits: 1,
});

/** A round amount on a chart's axis: `₺2.500`, `₺20 B`. */
export const formatPriceShort = (amount: number): string =>
  (amount < 10_000 ? roundFormat : compactFormat).format(amount);

/**
 * The discount badge's whole percentage for an old price (spec F2 §3 "Fiyat"), or `null` when
 * there is no old price above the current one. Display only.
 */
export function discountPercent(
  price: string,
  compareAtPrice: string | null | undefined,
): number | null {
  if (compareAtPrice == null) {
    return null;
  }
  const current = Number(price);
  const old = Number(compareAtPrice);
  if (!(old > current) || !(current > 0)) {
    return null;
  }
  const percent = Math.round((1 - current / old) * 100);
  return percent > 0 ? percent : null;
}

export const isZero = (amount: string): boolean => Number(amount) === 0;

/** How far along a bar towards `goal` is when `remaining` is missing, 0–100. Display only. */
export function progressPercent(remaining: string, goal: string): number {
  const target = Number(goal);
  if (!(target > 0)) {
    return 100;
  }
  return Math.min(100, Math.max(0, (1 - Number(remaining) / target) * 100));
}
