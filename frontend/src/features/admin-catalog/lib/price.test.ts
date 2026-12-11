// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { comparePrices, normalizePrice, toApiPrice, toInputPrice } from './price';

describe('prices', () => {
  it('accepts the Turkish decimal comma', () => {
    expect(normalizePrice(' 349,90 ')).toBe('349.90');
  });

  it.each([
    ['10', '9.99', 1],
    ['9.99', '10', -1],
    ['100', '99.99', 1],
    ['349.9', '349.90', 0],
    ['0349.90', '349.9', 0],
    ['349.91', '349.9', 1],
    ['1000000', '999999.99', 1],
  ])('compares %s with %s digit by digit', (a, b, expected) => {
    expect(comparePrices(a, b)).toBe(expected);
  });

  it('sends two decimals and shows the comma', () => {
    expect(toApiPrice('349.9')).toBe('349.90');
    expect(toApiPrice('12')).toBe('12.00');
    expect(toInputPrice('349.90')).toBe('349,90');
    expect(toInputPrice(undefined)).toBe('');
  });
});
