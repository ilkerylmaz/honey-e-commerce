import {
  Packaging,
  ProductSort,
  ProductType,
  type SearchProductsParams,
} from '@/shared/api/generated/model';

/** The list filters a visitor can pick (spec F2 §3 "Liste filtreleri"); the category comes from the path. */
export interface ListingFilters {
  type: ProductType[];
  weight: number[];
  packaging: Packaging[];
  origin: string[];
  harvestYear: number[];
}

export type FilterKey = keyof ListingFilters;
export type FilterValue = ListingFilters[FilterKey][number];

export const FILTER_KEYS = ['type', 'weight', 'packaging', 'origin', 'harvestYear'] as const;

export interface ListingState {
  filters: ListingFilters;
  /** `undefined` means the page's default order, which is not written to the URL. */
  sort: ProductSort | undefined;
}

/** The API accepts at most 10 values per filter (`@maxItems 10`). */
const MAX_VALUES = 10;
const MAX_ORIGIN_LENGTH = 100;

export const EMPTY_FILTERS: ListingFilters = {
  type: [],
  weight: [],
  packaging: [],
  origin: [],
  harvestYear: [],
};

function enumGuard<T extends string>(values: Record<string, T>) {
  const allowed = new Set<string>(Object.values(values));
  return (value: string): value is T => allowed.has(value);
}

const isProductType = enumGuard(ProductType);
const isPackaging = enumGuard(Packaging);
const isSort = enumGuard(ProductSort);

function positiveIntegers(values: string[]): number[] {
  return values.filter((value) => /^[1-9]\d{0,6}$/.test(value)).map(Number);
}

function distinct<T>(values: T[]): T[] {
  return [...new Set(values)].slice(0, MAX_VALUES);
}

/**
 * Reads filters and sort from the URL query. Anything the API would refuse (an unknown enum
 * value, a non-numeric weight, a sort the page does not offer) is dropped, so a hand-edited or
 * outdated link still opens a working list.
 */
export function readListing(
  search: URLSearchParams,
  allowedSorts: readonly ProductSort[],
): ListingState {
  const rawSort = search.get('sort');
  return {
    filters: {
      type: distinct(search.getAll('type').filter(isProductType)),
      weight: distinct(positiveIntegers(search.getAll('weight'))),
      packaging: distinct(search.getAll('packaging').filter(isPackaging)),
      origin: distinct(
        search
          .getAll('origin')
          .map((value) => value.trim())
          .filter((value) => value.length > 0 && value.length <= MAX_ORIGIN_LENGTH),
      ),
      harvestYear: distinct(
        positiveIntegers(search.getAll('harvestYear')).filter(
          (year) => year >= 1900 && year <= 2100,
        ),
      ),
    },
    sort:
      rawSort !== null && isSort(rawSort) && allowedSorts.includes(rawSort) ? rawSort : undefined,
  };
}

/** Writes the state into a copy of `search`, keeping unrelated keys such as `q`. */
export function writeListing(search: URLSearchParams, state: ListingState): URLSearchParams {
  const next = new URLSearchParams(search);
  for (const key of [...FILTER_KEYS, 'sort']) {
    next.delete(key);
  }
  for (const key of FILTER_KEYS) {
    for (const value of state.filters[key]) {
      next.append(key, String(value));
    }
  }
  if (state.sort) {
    next.set('sort', state.sort);
  }
  return next;
}

/** Adds the value to the filter, or removes it when it is already there. */
export function toggleFilter(
  filters: ListingFilters,
  key: FilterKey,
  value: FilterValue,
): ListingFilters {
  const current = filters[key] as FilterValue[];
  const next = current.includes(value)
    ? current.filter((item) => item !== value)
    : [...current, value];
  return { ...filters, [key]: next };
}

export function hasActiveFilters(filters: ListingFilters): boolean {
  return FILTER_KEYS.some((key) => filters[key].length > 0);
}

/** The list request for the state, without the page; empty filters are left out. */
export function toSearchParams(
  base: Pick<SearchProductsParams, 'category' | 'q'>,
  state: ListingState,
): SearchProductsParams {
  const params: SearchProductsParams = { ...base };
  for (const key of FILTER_KEYS) {
    if (state.filters[key].length > 0) {
      Object.assign(params, { [key]: state.filters[key] });
    }
  }
  if (state.sort) {
    params.sort = state.sort;
  }
  return params;
}
