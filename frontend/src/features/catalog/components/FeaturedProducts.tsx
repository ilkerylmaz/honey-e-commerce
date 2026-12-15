import { Check } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useSearchProducts } from '@/shared/api/generated/endpoints/catalog/catalog';
import type { CategoryResponse } from '@/shared/api/generated/model';
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/shared/ui/tabs';
import { categoryPath } from '../use-category-links';
import { LoadError } from '@/shared/ui/load-error';
import { ProductGrid, ProductGridSkeleton } from '@/shared/product/ProductGrid';

/** How many featured products the home page shows (spec F2 §9 "Ana sayfa"). */
export const FEATURED_SIZE = 8;
// Not a valid slug, so it cannot clash with a category.
const ALL = '*';

/**
 * "Kovan seçkisi" (Figma): the featured products, with a tab for all of them and one per
 * category. Only the open tab's products are requested.
 */
export function FeaturedProducts({ categories }: { categories: CategoryResponse[] }) {
  const { t } = useTranslation();
  const [tab, setTab] = useState(ALL);
  const tabs = [
    { value: ALL, label: t('catalog.home.featured.all') },
    ...categories.map((category) => ({ value: category.slug, label: category.name })),
  ];

  return (
    <Tabs value={tab} onValueChange={setTab} className="gap-6">
      <TabsList
        variant="line"
        aria-label={t('catalog.home.featured.tabs')}
        className="h-auto! w-full flex-wrap justify-start gap-3 p-0"
      >
        {tabs.map((item) => (
          <TabsTrigger
            key={item.value}
            value={item.value}
            className="h-12 flex-none rounded-control border border-line bg-surface px-5 text-control font-semibold text-ink after:hidden data-active:border-honey data-active:bg-honey data-active:text-ink"
          >
            {item.value === tab && <Check aria-hidden="true" />}
            {item.label}
          </TabsTrigger>
        ))}
      </TabsList>
      {tabs.map((item) => (
        <TabsContent key={item.value} value={item.value}>
          <FeaturedGrid
            category={item.value === ALL ? undefined : item.value}
            categoryName={item.label}
          />
        </TabsContent>
      ))}
    </Tabs>
  );
}

function FeaturedGrid({ category, categoryName }: { category?: string; categoryName: string }) {
  const { t } = useTranslation();
  const products = useSearchProducts({ featured: true, size: FEATURED_SIZE, category });

  if (products.isPending) {
    return <ProductGridSkeleton count={4} wide />;
  }
  if (products.isError) {
    return (
      <LoadError
        title={t('catalog.home.featured.loadFailed')}
        error={products.error}
        onRetry={() => void products.refetch()}
      />
    );
  }
  if (products.data.content.length === 0) {
    return (
      <div className="flex flex-col items-start gap-3 rounded-card border border-line bg-surface p-6">
        <p className="text-body text-muted-foreground">{t('catalog.home.featured.empty')}</p>
        {category && (
          <Link to={categoryPath(category)} className="link-text">
            {t('catalog.home.featured.seeCategory', { name: categoryName })}
          </Link>
        )}
      </div>
    );
  }
  return <ProductGrid products={products.data.content} wide />;
}
