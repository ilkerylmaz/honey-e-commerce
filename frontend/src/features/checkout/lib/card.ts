import { z } from '@/shared/forms/zod';

/*
 * What can be said about a card without asking the bank (spec F4 §5.8); the backend's CardRules say
 * the same. Nothing in here keeps, logs or sends a card.
 */

export type CardBrand = 'VISA' | 'MASTERCARD' | 'TROY' | 'AMEX';

export const digitsOf = (text: string) => text.replace(/\D/g, '');

/** From the first digits, so it is known while the number is being typed. */
export function cardBrand(number: string): CardBrand | null {
  const digits = digitsOf(number);
  if (/^3[47]/.test(digits)) {
    return 'AMEX';
  }
  if (/^9792/.test(digits)) {
    return 'TROY';
  }
  if (/^4/.test(digits)) {
    return 'VISA';
  }
  const prefix = Number(digits.slice(0, 4).padEnd(4, '0'));
  if (/^5[1-5]/.test(digits) || (digits.length >= 4 && prefix >= 2221 && prefix <= 2720)) {
    return 'MASTERCARD';
  }
  return null;
}

/** Groups of four, 4-6-5 on an American Express card. */
export function formatCardNumber(text: string): string {
  const amex = cardBrand(text) === 'AMEX';
  const digits = digitsOf(text).slice(0, amex ? 15 : 19);
  const groups = amex
    ? [digits.slice(0, 4), digits.slice(4, 10), digits.slice(10)]
    : (digits.match(/.{1,4}/g) ?? []);
  return groups.filter(Boolean).join(' ');
}

/**
 * `MM / YY` while typing. The separator comes with the first digit of the year, so that Backspace
 * can get past it. Browsers fill in `08/28` or `08/2028`.
 */
export function formatExpiry(text: string): string {
  const padded = /^\s*\d\s*\//.test(text) ? `0${text.trim()}` : text;
  let digits = digitsOf(padded);
  if (/^[2-9]/.test(digits)) {
    digits = `0${digits}`;
  }
  const month = digits.slice(0, 2);
  const typedYear = digits.slice(2, 6);
  const year = typedYear.length === 4 ? typedYear.slice(2) : typedYear.slice(0, 2);
  return year ? `${month} / ${year}` : month;
}

export const formatCvc = (text: string, cardNumber: string) =>
  digitsOf(text).slice(0, cardBrand(cardNumber) === 'AMEX' ? 4 : 3);

/** The two fields the API wants, or null while the text is not a month and a year. */
export function parseExpiry(text: string): { month: string; year: string } | null {
  const match = /^(0[1-9]|1[0-2]) \/ (\d{2})$/.exec(text);
  return match ? { month: match[1]!, year: `20${match[2]}` } : null;
}

/** The last digit is the right check digit (Luhn). */
function passesLuhn(digits: string): boolean {
  let sum = 0;
  for (let i = 0; i < digits.length; i++) {
    let digit = Number(digits[digits.length - 1 - i]);
    if (i % 2 === 1) {
      digit *= 2;
      if (digit > 9) {
        digit -= 9;
      }
    }
    sum += digit;
  }
  return sum % 10 === 0;
}

const monthInShop = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Europe/Istanbul',
  year: 'numeric',
  month: '2-digit',
});

/** A card is good until the end of the month printed on it. */
function isGood(expiry: string): boolean {
  const parsed = parseExpiry(expiry);
  if (!parsed) {
    return false;
  }
  const parts = monthInShop.formatToParts(new Date());
  const part = (type: string) => parts.find((candidate) => candidate.type === type)?.value ?? '';
  return `${parsed.year}${parsed.month}` >= `${part('year')}${part('month')}`;
}

export const cardSchema = z
  .object({
    cardHolderName: z
      .string()
      .trim()
      .min(1, 'NotBlank')
      .regex(/^[^\p{Cc}\p{Cf}]*$/u, 'CARD_HOLDER_INVALID')
      .min(2, 'Size')
      .max(100, 'Size'),
    cardNumber: z
      .string()
      .min(1, 'NotBlank')
      .transform(digitsOf)
      .refine((digits) => /^\d{13,19}$/.test(digits) && passesLuhn(digits), 'CARD_NUMBER_INVALID'),
    expiry: z.string().min(1, 'NotBlank').refine(isGood, 'CARD_EXPIRED'),
    cvc: z.string().min(1, 'NotBlank'),
  })
  .superRefine(({ cardNumber, cvc }, context) => {
    if (cvc.length !== (cardBrand(cardNumber) === 'AMEX' ? 4 : 3)) {
      context.addIssue({ code: 'custom', path: ['cvc'], message: 'CARD_CVC_INVALID' });
    }
  });
