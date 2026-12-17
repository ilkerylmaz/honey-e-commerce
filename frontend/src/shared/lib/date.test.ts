import { describe, expect, it } from 'vitest';
import { formatDate, formatDateTime } from './date';

describe('dates', () => {
  it('shows an instant as the day in Turkey', () => {
    expect(formatDate('2026-12-31T22:30:00Z')).toBe('1 Ocak 2027');
  });

  it('adds the Turkish time of day', () => {
    expect(formatDateTime('2026-12-16T11:32:00Z')).toMatch(/^16 Aralık 2026.*14:32$/);
  });
});
