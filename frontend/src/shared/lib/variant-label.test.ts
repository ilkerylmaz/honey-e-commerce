import { describe, expect, it } from 'vitest';
import i18n from '@/i18n';
import { variantLabel } from './variant-label';

const t = i18n.t.bind(i18n);

describe('variantLabel', () => {
  it.each([
    [{ weightGrams: 250, packaging: 'GLASS' as const }, '250 g · Cam'],
    [{ weightGrams: 1000, packaging: 'TIN' as const }, '1 kg · Teneke'],
    [{ weightGrams: 1500 }, '1,5 kg'],
    [{ volumeMl: 20, packaging: 'OTHER' as const }, '20 ml · Diğer ambalaj'],
    [{ weightGrams: 450, volumeMl: 330, packaging: 'COMB' as const }, '450 g · 330 ml · Petek'],
    [{ weightGrams: 250, volumeMl: null, packaging: null }, '250 g'],
  ])('labels %j', (variant, expected) => {
    expect(variantLabel(variant, t)).toBe(expected);
  });
});
