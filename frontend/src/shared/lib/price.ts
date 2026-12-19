/*
 * Prices as the admin types them (`349,90`) and as the API takes them (`"349.90"`, ADR-0006).
 * Only string handling: the client never calculates with money.
 */

/** At most 7 integer digits and 2 decimals: 0.01-9 999 999.99 (spec F2 §6.2). */
const PRICE_PATTERN = /^\d{1,7}(\.\d{1,2})?$/;

/** Trims and accepts the Turkish decimal comma. */
export function normalizePrice(input: string): string {
  return input.trim().replace(',', '.');
}

export function isPriceFormat(value: string): boolean {
  return PRICE_PATTERN.test(value);
}

/** For a value in the price format: true unless every digit is zero. */
export function isPositivePrice(value: string): boolean {
  return /[1-9]/.test(value);
}

function parts(value: string): [string, string] {
  const [whole = '0', fraction = ''] = value.split('.');
  return [whole.replace(/^0+(?=\d)/, ''), fraction.padEnd(2, '0')];
}

/** Compares two values in the price format digit by digit: -1, 0 or 1. */
export function comparePrices(a: string, b: string): number {
  const [wholeA, fractionA] = parts(a);
  const [wholeB, fractionB] = parts(b);
  if (wholeA.length !== wholeB.length) {
    return wholeA.length < wholeB.length ? -1 : 1;
  }
  const left = wholeA + fractionA;
  const right = wholeB + fractionB;
  return left === right ? 0 : left < right ? -1 : 1;
}

/** `349.9` → `"349.90"`: the API's two-decimal form. */
export function toApiPrice(value: string): string {
  const [whole, fraction] = parts(value);
  return `${whole}.${fraction}`;
}

/** `"349.90"` → `349,90`: the API's value in the form the admin types. */
export function toInputPrice(value: string | null | undefined): string {
  return value == null ? '' : value.replace('.', ',');
}
