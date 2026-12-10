import { describe, expect, it } from 'vitest';
import { discountPercent, formatPrice } from './money';

// CLDR tr-TR puts the symbol first (₺349,90), as the announcement bar does (₺750).
const normalize = (text: string) => text.replace(/\s/g, ' ');

describe('formatPrice', () => {
  it.each([
    ['349.90', '₺349,90'],
    ['1250.00', '₺1.250,00'],
    ['9999999.99', '₺9.999.999,99'],
  ])('formats %s', (amount, expected) => {
    expect(normalize(formatPrice(amount))).toBe(normalize(expected));
  });
});

describe('discountPercent', () => {
  it.each([
    ['300.00', '400.00', 25],
    ['349.90', '400.00', 13],
    ['99.00', '100.00', 1],
  ])('is %s against %s → %i', (price, compareAt, expected) => {
    expect(discountPercent(price, compareAt)).toBe(expected);
  });

  it.each([
    ['300.00', null],
    ['300.00', undefined],
    ['300.00', '300.00'],
    ['300.00', '200.00'],
    ['399.99', '400.00'],
  ])('has no badge for %s against %s', (price, compareAt) => {
    expect(discountPercent(price, compareAt)).toBeNull();
  });
});
