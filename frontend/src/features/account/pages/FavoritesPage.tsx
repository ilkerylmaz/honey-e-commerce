import { useInfiniteQuery } from '@tanstack/react-query';
import { Heart } from 'lucide-react';
import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import {
  getListFavoritesQueryKey,
  listFavorites,
  useListFavoriteIds,
} from '@/shared/api/generated/endpoints/favorites/favorites';
import { ProductGrid, ProductGridSkeleton } from '@/shared/product/ProductGrid';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { AccountSection } from '../components/AccountSection';

const PAGE_SIZE = 24;

/** The account menu takes its share of the width, so the columns come later than in the shop. */
const columns = 'md:grid-cols-1 lg:grid-cols-2 xl:grid-cols-3';

/** `/hesabim/favoriler`: newest first. Emptying a heart takes the card off the list. */
export function FavoritesPage() {
  const { t } = useTranslation();
  const favorites = useInfiniteQuery({
    // The suffix keeps these pages apart from a plain useListFavorites cache entry.
    queryKey: [...getListFavoritesQueryKey(), 'pages'],
    queryFn: ({ pageParam, signal }) =>
      listFavorites({ page: pageParam, size: PAGE_SIZE }, { signal }),
    initialPageParam: 0,
    getNextPageParam: (last) =>
      last.page.number + 1 < last.page.totalPages ? last.page.number + 1 : undefined,
  });
  // Changed at once by the hearts, and back if the server refuses. Always read anew here, so
  // products added on another device are not taken for removed ones.
  const { data: ids } = useListFavoriteIds({ query: { refetchOnMount: 'always' } });

  const loaded = favorites.data?.pages.flatMap((page) => page.content) ?? [];
  const products = ids ? loaded.filter((product) => ids.includes(product.id)) : loaded;

  // A removed card takes the focused heart with it: keep the focus in the list.
  const listRef = useRef<HTMLDivElement>(null);
  const shown = useRef(0);
  useEffect(() => {
    if (products.length < shown.current && document.activeElement === document.body) {
      listRef.current?.focus({ preventScroll: true });
    }
    shown.current = products.length;
  }, [products.length]);

  return (
    <AccountSection title={t('account.favorites.title')} lead={t('account.favorites.lead')}>
      <div
        ref={listRef}
        tabIndex={-1}
        role="group"
        aria-label={t('account.favorites.title')}
        className="flex flex-col gap-6 outline-none"
      >
        {products.length > 0 ? (
          <>
            <ProductGrid products={products} className={columns} />
            {favorites.isFetchNextPageError && (
              <LoadError
                title={t('catalog.listing.loadMoreFailed')}
                error={favorites.error}
                onRetry={() => void favorites.fetchNextPage()}
              />
            )}
            {favorites.hasNextPage && !favorites.isFetchNextPageError && (
              <Button
                variant="outline"
                size="lg"
                className="self-center"
                // Also while the list is read again after a removal, which moves the page borders.
                disabled={favorites.isFetching}
                onClick={() => void favorites.fetchNextPage()}
              >
                {favorites.isFetchingNextPage
                  ? t('catalog.listing.loadingMore')
                  : t('catalog.listing.loadMore')}
              </Button>
            )}
          </>
        ) : favorites.isError ? (
          <LoadError
            title={t('account.favorites.loadFailed')}
            error={favorites.error}
            onRetry={() => void favorites.refetch()}
          />
        ) : favorites.isPending || favorites.hasNextPage ? (
          <ProductGridSkeleton count={3} className={columns} />
        ) : (
          <div className="flex flex-col items-start gap-3 rounded-[20px] border border-line bg-paper p-6">
            <Heart aria-hidden="true" className="size-6 text-link" />
            <h3 className="font-sans text-lg font-semibold text-ink">
              {t('account.favorites.emptyTitle')}
            </h3>
            <p className="text-body text-muted-foreground">{t('account.favorites.emptyText')}</p>
            <Button asChild size="lg" className="mt-1">
              <Link to="/">{t('account.favorites.browse')}</Link>
            </Button>
          </div>
        )}
      </div>
    </AccountSection>
  );
}
