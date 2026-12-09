/*
 * Turkish phone numbers (spec F1-auth §6.2). The backend stores `+90` and 10 digits; people type
 * the national form, `05XX XXX XX XX`, so the forms convert in both directions.
 */

const SEPARATORS = /[\s().-]/g;
const NATIONAL_NUMBER = /^[1-9]\d{9}$/;

/**
 * The `+90XXXXXXXXXX` form of what was typed, or null if it is not a Turkish number.
 * Accepts `05321234567`, `0532 123 45 67`, `532 123 45 67`, `+90 532 123 45 67` and `90532...`.
 */
export function toE164Phone(input: string): string | null {
  const compact = input.replace(SEPARATORS, '');
  let national: string;
  if (compact.startsWith('+90')) {
    national = compact.slice(3);
  } else if (compact.startsWith('90') && compact.length === 12) {
    national = compact.slice(2);
  } else if (compact.startsWith('0')) {
    national = compact.slice(1);
  } else {
    national = compact;
  }
  return NATIONAL_NUMBER.test(national) ? `+90${national}` : null;
}

/** `+905321234567` → `0532 123 45 67`. Anything else is returned unchanged; nothing → ''. */
export function formatPhone(e164: string | null | undefined): string {
  if (!e164) {
    return '';
  }
  const match = /^\+90(\d{3})(\d{3})(\d{2})(\d{2})$/.exec(e164);
  return match ? `0${match[1]} ${match[2]} ${match[3]} ${match[4]}` : e164;
}
