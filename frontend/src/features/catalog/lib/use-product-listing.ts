import { useInfiniteQuery } from '@tanstack/react-query';
import { useCallback, useMemo } from 'react';
import { useSearchParams } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import {
  getSearchProductsQueryKey,
  searchProducts,
  useGetProductFilters,
} from '@/shared/api/generated/endpoints/catalog/catalog';
import type {
  ProductFiltersResponse,
  ProductSort,
  SearchProductsParams,
} from '@/shared/api/generated/model';
import {
  EMPTY_FILTERS,
  type FilterKey,
  type FilterValue,
  type ListingState,
  readListing,
  toggleFilter,
  toSearchParams,
  writeListing,
} from './listing-params';

/** Products per "Daha fazla yükle" step (spec F2 §3 "Sayfalama"). */
export const PAGE_SIZE = 12;

type ListingOptions = {
  /** What the list is scoped to: a category slug or a search text. */
  base: Pick<SearchProductsParams, 'category' | 'q'>;
  /** Sort orders the page offers; the first is its default and is never written to the URL. */
  sorts: readonly ProductSort[];
  /** `false` while the page cannot ask yet, e.g. a search text that is too short. */
  enabled?: boolean;
};

const isNotFound = (error: unknown) => error instanceof ApiError && error.status === 404;

/**
 * A product list whose filters and sort live in the URL query (spec F2 §9 "Liste") and whose pages
 * are appended by "Daha fazla yükle". The page number is kept in memory only.
 */
export function useProductListing({ base, sorts, enabled = true }: ListingOptions) {
  const [searchParams, setSearchParams] = useSearchParams();
  const state = useMemo(() => readListing(searchParams, sorts), [searchParams, sorts]);
  const params = useMemo(() => toSearchParams(base, state), [base, state]);

  const products = useInfiniteQuery({
    // The suffix keeps these pages apart from a plain useSearchProducts cache entry.
    queryKey: [...getSearchProductsQueryKey(params), 'pages'],
    queryFn: ({ pageParam, signal }) =>
      searchProducts({ ...params, page: pageParam, size: PAGE_SIZE }, { signal }),
    initialPageParam: 0,
    getNextPageParam: (last) =>
      last.page.number + 1 < last.page.totalPages ? last.page.number + 1 : undefined,
    enabled,
  });

  // Filter values for the scope. Types come from the scope alone, so picking one type does not
  // hide the others; the remaining groups follow the picked types.
  const filterBase = { category: base.category };
  const allFilters = useGetProductFilters(filterBase, { query: { enabled } });
  const pickedTypes = state.filters.type;
  const narrowedFilters = useGetProductFilters(
    { ...filterBase, type: pickedTypes },
    { query: { enabled: enabled && pickedTypes.length > 0 } },
  );
  const narrowed = pickedTypes.length > 0 ? narrowedFilters.data : undefined;
  const options: ProductFiltersResponse | undefined = allFilters.data && {
    ...(narrowed ?? allFilters.data),
    types: allFilters.data.types,
  };

  const update = useCallback(
    (next: ListingState) =>
      setSearchParams(writeListing(searchParams, next), { preventScrollReset: true }),
    [searchParams, setSearchParams],
  );

  return {
    state,
    defaultSort: sorts[0],
    products,
    items: products.data?.pages.flatMap((page) => page.content) ?? [],
    total: products.data?.pages[0]?.page.totalElements,
    filterOptions: options,
    /**
     * Why the filter values could not be loaded (a `404` shows as not found instead). When only
     * the narrowed request fails, the scope's own values stay on offer.
     */
    filtersError: allFilters.error,
    retryFilters: () => void allFilters.refetch(),
    notFound: isNotFound(products.error) || isNotFound(allFilters.error),
    toggle: (key: FilterKey, value: FilterValue) =>
      update({ ...state, filters: toggleFilter(state.filters, key, value) }),
    clearFilters: () => update({ ...state, filters: EMPTY_FILTERS }),
    setSort: (sort: ProductSort) =>
      update({ ...state, sort: sort === sorts[0] ? undefined : sort }),
  };
}

export type ProductListing = ReturnType<typeof useProductListing>;
