import { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import type { ProductSort } from '@/shared/api/generated/model';
import { Alert, AlertDescription } from '@/shared/ui/alert';
import { ProductListingView } from '../components/ProductListingView';
import { MAX_QUERY_LENGTH } from '../components/SearchBox';
import { useProductListing } from '../lib/use-product-listing';

const SORTS: readonly ProductSort[] = ['relevance', 'featured', 'newest'];
const MIN_QUERY_LENGTH = 2;

/**
 * `/arama?q=`: search results with the list's filters and sort (spec F2 §9 "Arama"). A text the
 * API would refuse (shorter than 2 characters) is not sent; the page says why instead.
 */
export function SearchPage() {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const query = (searchParams.get('q') ?? '').trim().slice(0, MAX_QUERY_LENGTH);
  const searchable = query.length >= MIN_QUERY_LENGTH;
  const base = useMemo(() => ({ q: query }), [query]);
  const listing = useProductListing({ base, sorts: SORTS, enabled: searchable });

  return (
    <div className="flex flex-col gap-6">
      <title>
        {searchable
          ? `${query} · ${t('catalog.search.title')} · ${t('app.name')}`
          : `${t('catalog.search.title')} · ${t('app.name')}`}
      </title>
      <div className="flex flex-col gap-2">
        <h1 className="text-[2.75rem] leading-[1.06] tracking-[-0.03em] text-ink md:text-page">
          {t('catalog.search.title')}
        </h1>
        {searchable && listing.total !== undefined ? (
          <p role="status" className="text-body text-muted-foreground">
            {t('catalog.search.resultCount', { query, count: listing.total })}
          </p>
        ) : (
          <p className="text-body text-muted-foreground">{t('catalog.search.lead')}</p>
        )}
      </div>
      {searchable ? (
        <ProductListingView
          listing={listing}
          sorts={SORTS}
          empty={
            <div className="flex flex-col items-start gap-2 rounded-card border border-line bg-surface p-6">
              <h2 className="font-sans text-lg font-semibold text-ink">
                {t('catalog.search.emptyTitle', { query })}
              </h2>
              <p className="text-body text-muted-foreground">{t('catalog.search.emptyText')}</p>
            </div>
          }
        />
      ) : (
        <Alert>
          <AlertDescription className="text-ink">{t('catalog.search.tooShort')}</AlertDescription>
        </Alert>
      )}
    </div>
  );
}
