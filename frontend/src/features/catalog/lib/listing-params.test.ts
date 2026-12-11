import { describe, expect, it } from 'vitest';
import {
  EMPTY_FILTERS,
  hasActiveFilters,
  readListing,
  toggleFilter,
  toSearchParams,
  writeListing,
} from './listing-params';

const categorySorts = ['featured', 'newest'] as const;

describe('readListing', () => {
  it('reads repeated filter keys and the sort', () => {
    const state = readListing(
      new URLSearchParams(
        'type=HONEY&type=POLLEN&weight=450&packaging=GLASS&origin=Erzurum&harvestYear=2025&sort=newest',
      ),
      categorySorts,
    );

    expect(state).toEqual({
      filters: {
        type: ['HONEY', 'POLLEN'],
        weight: [450],
        packaging: ['GLASS'],
        origin: ['Erzurum'],
        harvestYear: [2025],
      },
      sort: 'newest',
    });
  });

  it('drops what the API would refuse and repeated values', () => {
    const state = readListing(
      new URLSearchParams(
        'type=honey&type=HONEY&type=HONEY&weight=0&weight=-5&weight=1.5&weight=abc&weight=1000' +
          '&packaging=BOX&origin=%20%20&harvestYear=1800&harvestYear=2024&sort=relevance',
      ),
      categorySorts,
    );

    expect(state.filters).toEqual({
      type: ['HONEY'],
      weight: [1000],
      packaging: [],
      origin: [],
      harvestYear: [2024],
    });
    expect(state.sort).toBeUndefined();
  });

  it('keeps at most 10 values of a filter', () => {
    const search = new URLSearchParams();
    for (let grams = 100; grams <= 1500; grams += 100) {
      search.append('weight', String(grams));
    }
    expect(readListing(search, categorySorts).filters.weight).toHaveLength(10);
  });
});

describe('writeListing', () => {
  it('replaces the listing keys and keeps the others', () => {
    const next = writeListing(new URLSearchParams('q=bal&weight=250&sort=newest'), {
      filters: { ...EMPTY_FILTERS, packaging: ['TIN', 'GLASS'] },
      sort: undefined,
    });

    expect(next.toString()).toBe('q=bal&packaging=TIN&packaging=GLASS');
  });
});

describe('toggleFilter', () => {
  it('adds a missing value and removes a present one', () => {
    const added = toggleFilter(EMPTY_FILTERS, 'origin', 'Artvin');
    expect(added.origin).toEqual(['Artvin']);
    expect(hasActiveFilters(added)).toBe(true);

    const removed = toggleFilter(added, 'origin', 'Artvin');
    expect(removed.origin).toEqual([]);
    expect(hasActiveFilters(removed)).toBe(false);
  });
});

describe('toSearchParams', () => {
  it('leaves out empty filters and the default sort', () => {
    expect(
      toSearchParams(
        { category: 'bal' },
        { filters: { ...EMPTY_FILTERS, weight: [450] }, sort: undefined },
      ),
    ).toEqual({ category: 'bal', weight: [450] });
  });
});
