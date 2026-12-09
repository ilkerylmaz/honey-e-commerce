import { describe, expect, it } from 'vitest';
import { formatPhone, toE164Phone } from './phone';

describe('toE164Phone', () => {
  it.each([
    ['05321234567', '+905321234567'],
    ['0532 123 45 67', '+905321234567'],
    ['(0532) 123-45-67', '+905321234567'],
    ['532 123 45 67', '+905321234567'],
    ['+90 532 123 45 67', '+905321234567'],
    ['905321234567', '+905321234567'],
    ['0212 555 00 11', '+902125550011'],
  ])('converts %s', (input, expected) => {
    expect(toE164Phone(input)).toBe(expected);
  });

  it.each(['', '0532', '053212345678', '00532123456', '0532abc4567', '+1 532 123 45 67'])(
    'rejects %j',
    (input) => {
      expect(toE164Phone(input)).toBeNull();
    },
  );
});

describe('formatPhone', () => {
  it('shows a stored number in the national form', () => {
    expect(formatPhone('+905321234567')).toBe('0532 123 45 67');
  });

  it('leaves an unexpected value alone and shows nothing for no number', () => {
    expect(formatPhone('+15551234567')).toBe('+15551234567');
    expect(formatPhone(undefined)).toBe('');
    expect(formatPhone('')).toBe('');
  });

  it('round-trips with toE164Phone', () => {
    expect(toE164Phone(formatPhone('+905051112233'))).toBe('+905051112233');
  });
});
