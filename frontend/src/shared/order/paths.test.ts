import { describe, expect, it } from 'vitest';
import { readOrderNumber } from './paths';

describe('readOrderNumber', () => {
  it('takes an order number', () => {
    expect(readOrderNumber('KV-2026-000123')).toBe('KV-2026-000123');
  });

  it.each(['../me', '..', 'KV-1/cancel', 'KV-1?page=1', 'KV-1#x', '%2e%2e', '', null, undefined])(
    'refuses %s, which would change the path of a request',
    (value) => {
      expect(readOrderNumber(value)).toBe('');
    },
  );
});
