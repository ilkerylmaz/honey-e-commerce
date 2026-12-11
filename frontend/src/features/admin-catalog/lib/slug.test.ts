// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { SLUG_MAX, SLUG_PATTERN, slugify } from './slug';

describe('slugify', () => {
  it.each([
    ['Çiçek Balı', 'cicek-bali'],
    ['Kestane Balı', 'kestane-bali'],
    ['ÇAM BALI', 'cam-bali'],
    ['İğne Yaprağı Şişesi', 'igne-yapragi-sisesi'],
    ['Öğütülmüş Üzüm', 'ogutulmus-uzum'],
    ['IĞDIR', 'igdir'],
    ['ığıl şöğüç', 'igil-soguc'],
    ['Anzer Yaylası Çiçek Balı (1 kg)', 'anzer-yaylasi-cicek-bali-1-kg'],
    ['  --Propolis  %30 -- damla!  ', 'propolis-30-damla'],
    ['Crème brûlée', 'creme-brulee'],
  ])('turns %j into %j', (name, slug) => {
    expect(slugify(name)).toBe(slug);
    expect(slug).toMatch(SLUG_PATTERN);
  });

  it('is empty for a name without letters or digits', () => {
    expect(slugify(' – ! ')).toBe('');
  });

  it('stays within 120 characters and does not end with a hyphen', () => {
    const slug = slugify(`${'a'.repeat(119)} bal`);

    expect(slug.length).toBeLessThanOrEqual(SLUG_MAX);
    expect(slug).toMatch(SLUG_PATTERN);
  });
});
