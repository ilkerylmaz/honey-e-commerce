import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  cardBrand,
  cardSchema,
  formatCardNumber,
  formatCvc,
  formatExpiry,
  parseExpiry,
} from './card';

const valid = {
  cardHolderName: 'Deniz Kaya',
  cardNumber: '5528 7900 0000 0008',
  expiry: '12 / 30',
  cvc: '123',
};

/** The first error of each field, which is the one the form shows. */
function errorsOf(input: Partial<typeof valid>) {
  const result = cardSchema.safeParse({ ...valid, ...input });
  return result.success
    ? {}
    : Object.fromEntries(
        [...result.error.issues].reverse().map(({ path, message }) => [path[0], message]),
      );
}

describe('cardBrand', () => {
  it.each([
    ['4', 'VISA'],
    ['51', 'MASTERCARD'],
    ['55', 'MASTERCARD'],
    ['2221', 'MASTERCARD'],
    ['2720', 'MASTERCARD'],
    ['2721', null],
    ['2220', null],
    ['222', null],
    ['9792', 'TROY'],
    ['34', 'AMEX'],
    ['37', 'AMEX'],
    ['6', null],
    ['', null],
  ])('%s → %s', (number, brand) => expect(cardBrand(number)).toBe(brand));
});

describe('formatting', () => {
  it('groups the number by four, an American Express one 4-6-5', () => {
    expect(formatCardNumber('5528790000000008')).toBe('5528 7900 0000 0008');
    expect(formatCardNumber('5528-79a')).toBe('5528 79');
    expect(formatCardNumber('374427000000003')).toBe('3744 270000 00003');
    expect(formatCardNumber('3744270000000039')).toBe('3744 270000 00003');
    expect(formatCardNumber('')).toBe('');
  });

  it.each([
    ['1', '1'],
    ['5', '05'],
    ['12', '12'],
    ['123', '12 / 3'],
    ['1230', '12 / 30'],
    ['12 / ', '12'],
    ['8/28', '08 / 28'],
    ['08/2028', '08 / 28'],
    ['', ''],
  ])('writes the expiry date %s as %s', (typed, shown) => expect(formatExpiry(typed)).toBe(shown));

  it('allows four digits of security code on an American Express card only', () => {
    expect(formatCvc('12345', '5528')).toBe('123');
    expect(formatCvc('12345', '3744')).toBe('1234');
  });

  it('reads the expiry date', () => {
    expect(parseExpiry('08 / 30')).toEqual({ month: '08', year: '2030' });
    expect(parseExpiry('13 / 30')).toBeNull();
    expect(parseExpiry('08 / 3')).toBeNull();
  });
});

describe('cardSchema', () => {
  afterEach(() => vi.useRealTimers());

  it('sends the number as digits', () => {
    expect(cardSchema.parse(valid).cardNumber).toBe('5528790000000008');
  });

  it('names what is wrong with each field', () => {
    expect(errorsOf({ cardHolderName: ' ', cardNumber: '', expiry: '', cvc: '' })).toMatchObject({
      cardHolderName: 'NotBlank',
      cardNumber: 'NotBlank',
      expiry: 'NotBlank',
      cvc: 'NotBlank',
    });
    // One digit off: the check digit is wrong.
    expect(errorsOf({ cardNumber: '5528 7900 0000 0009' })).toEqual({
      cardNumber: 'CARD_NUMBER_INVALID',
    });
    expect(errorsOf({ expiry: '13 / 30' })).toEqual({ expiry: 'CARD_EXPIRED' });
    expect(errorsOf({ cvc: '12' })).toEqual({ cvc: 'CARD_CVC_INVALID' });
    expect(errorsOf({ cardNumber: '3744 270000 00003' })).toEqual({ cvc: 'CARD_CVC_INVALID' });
    expect(errorsOf({ cardNumber: '3744 270000 00003', cvc: '1234' })).toEqual({});
  });

  it('takes a card until the end of its month in Istanbul', () => {
    vi.useFakeTimers({ now: new Date('2030-12-31T20:59:59Z') });
    expect(errorsOf({ expiry: '12 / 30' })).toEqual({});
    vi.setSystemTime(new Date('2030-12-31T21:00:00Z'));
    expect(errorsOf({ expiry: '12 / 30' })).toEqual({ expiry: 'CARD_EXPIRED' });
  });
});
