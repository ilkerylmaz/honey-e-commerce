import { SlidersHorizontal } from 'lucide-react';
import { type ReactNode, useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ProductSort } from '@/shared/api/generated/model';
import { Button } from '@/shared/ui/button';
import { NativeSelect } from '@/shared/ui/native-select';
import {
  Sheet,
  SheetClose,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from '@/shared/ui/sheet';
import { FILTER_KEYS, hasActiveFilters } from '../lib/listing-params';
import type { ProductListing } from '../lib/use-product-listing';
import { FilterPanel } from './FilterPanel';
import { LoadError } from '@/shared/ui/load-error';
import { ProductGrid, ProductGridSkeleton } from '@/shared/product/ProductGrid';

type ProductListingViewProps = {
  listing: ProductListing;
  sorts: readonly ProductSort[];
  /** Above the list, e.g. category chips or the result count. */
  toolbarStart?: ReactNode;
  /** Shown when the list is empty and no filter is picked. */
  empty: ReactNode;
};

/**
 * Filters (a sidebar on wide screens, a sheet on narrow ones), sort, the product grid and
 * "Daha fazla yükle" (spec F2 §9 "Liste").
 */
export function ProductListingView({
  listing,
  sorts,
  toolbarStart,
  empty,
}: ProductListingViewProps) {
  const { t } = useTranslation();
  const sortId = useId();
  const [filtersOpen, setFiltersOpen] = useState(false);
  const { state, products, items } = listing;
  const filtering = hasActiveFilters(state.filters);
  const pickedCount = FILTER_KEYS.reduce((sum, key) => sum + state.filters[key].length, 0);

  const panel = (
    <FilterPanel
      options={listing.filterOptions}
      filters={state.filters}
      onToggle={listing.toggle}
      onClear={listing.clearFilters}
      error={listing.filtersError}
      onRetry={listing.retryFilters}
    />
  );

  return (
    <div className="grid gap-8 lg:grid-cols-[240px_minmax(0,1fr)]">
      <aside aria-labelledby={`${sortId}-filters`} className="hidden lg:block">
        <h2 id={`${sortId}-filters`} className="mb-5 font-sans text-lg font-semibold text-ink">
          {t('catalog.listing.filters')}
        </h2>
        {panel}
      </aside>

      <div className="flex min-w-0 flex-col gap-6">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="flex min-w-0 flex-wrap items-center gap-3">{toolbarStart}</div>
          <div className="flex items-end gap-3">
            <Sheet open={filtersOpen} onOpenChange={setFiltersOpen}>
              <Button
                variant="outline"
                className="h-12 lg:hidden"
                onClick={() => setFiltersOpen(true)}
              >
                <SlidersHorizontal aria-hidden="true" />
                {pickedCount > 0
                  ? t('catalog.listing.openFiltersCount', { count: pickedCount })
                  : t('catalog.listing.openFilters')}
              </Button>
              <SheetContent
                side="left"
                className="w-full bg-paper sm:max-w-sm"
                showCloseButton={false}
              >
                <SheetHeader className="px-5 pt-5">
                  <SheetTitle className="font-heading text-[2rem] font-normal">
                    {t('catalog.listing.filters')}
                  </SheetTitle>
                  <SheetDescription>{t('catalog.listing.filtersHint')}</SheetDescription>
                </SheetHeader>
                <div className="flex-1 overflow-y-auto px-5">{panel}</div>
                <SheetFooter className="border-t border-line px-5 py-4">
                  <SheetClose asChild>
                    <Button size="lg">{t('catalog.listing.showResults')}</Button>
                  </SheetClose>
                </SheetFooter>
              </SheetContent>
            </Sheet>
            <div className="flex flex-col gap-1.5">
              <label htmlFor={sortId} className="text-sm font-semibold text-ink">
                {t('catalog.listing.sort')}
              </label>
              <NativeSelect
                id={sortId}
                className="w-48"
                value={state.sort ?? listing.defaultSort}
                onChange={(event) => listing.setSort(event.target.value as ProductSort)}
              >
                {sorts.map((sort) => (
                  <option key={sort} value={sort}>
                    {t(`catalog.listing.sortOptions.${sort}`)}
                  </option>
                ))}
              </NativeSelect>
            </div>
          </div>
        </div>

        {products.isPending ? (
          <ProductGridSkeleton count={6} />
        ) : products.isError && items.length === 0 ? (
          <LoadError
            title={t('catalog.listing.loadFailed')}
            error={products.error}
            onRetry={() => void products.refetch()}
          />
        ) : items.length === 0 ? (
          filtering ? (
            <div className="flex flex-col items-start gap-3 rounded-card border border-line bg-surface p-6">
              <h2 className="font-sans text-lg font-semibold text-ink">
                {t('catalog.listing.noMatchTitle')}
              </h2>
              <p className="text-body text-muted-foreground">{t('catalog.listing.noMatchText')}</p>
              <Button variant="outline" onClick={listing.clearFilters}>
                {t('catalog.listing.clearFilters')}
              </Button>
            </div>
          ) : (
            empty
          )
        ) : (
          <>
            <ProductGrid products={items} />
            {products.isFetchNextPageError && (
              <LoadError
                title={t('catalog.listing.loadMoreFailed')}
                error={products.error}
                onRetry={() => void products.fetchNextPage()}
              />
            )}
            {products.hasNextPage && !products.isFetchNextPageError && (
              <Button
                variant="outline"
                size="lg"
                className="self-center"
                disabled={products.isFetchingNextPage}
                onClick={() => void products.fetchNextPage()}
              >
                {products.isFetchingNextPage
                  ? t('catalog.listing.loadingMore')
                  : t('catalog.listing.loadMore')}
              </Button>
            )}
          </>
        )}
      </div>
    </div>
  );
}
