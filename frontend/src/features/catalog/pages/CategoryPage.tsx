import { Check } from 'lucide-react';
import { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { useListCategories } from '@/shared/api/generated/endpoints/catalog/catalog';
import type { CategoryResponse, ProductSort } from '@/shared/api/generated/model';
import { cn } from '@/shared/lib/utils';
import { Skeleton } from '@/shared/ui/skeleton';
import { Breadcrumb } from '@/shared/ui/breadcrumb';
import { NotFoundNotice } from '../components/NotFoundNotice';
import { ProductListingView } from '../components/ProductListingView';
import { categoryImage } from '../lib/category-images';
import { useProductListing } from '../lib/use-product-listing';
import { categoryPath } from '../use-category-links';

const SORTS: readonly ProductSort[] = ['featured', 'newest'];

/** `/kategori/:slug`: one category's products with filters, sort and "Daha fazla yükle" (spec F2 §9). */
export function CategoryPage() {
  const { slug = '' } = useParams();
  // A new category starts from its own filters, scroll and pages.
  return <CategoryListing key={slug} slug={slug} />;
}

function CategoryListing({ slug }: { slug: string }) {
  const { t } = useTranslation();
  const categories = useListCategories();
  const category = categories.data?.find((item) => item.slug === slug);
  const base = useMemo(() => ({ category: slug }), [slug]);
  const listing = useProductListing({ base, sorts: SORTS });

  // Only the products API decides that a category does not exist: the category list may be a few
  // minutes old (the header caches it), so a missing entry just means its name is not known yet.
  if (listing.notFound) {
    return <NotFoundNotice text={t('catalog.notFound')} />;
  }

  const name = category?.name ?? (categories.isPending ? undefined : t('catalog.category.title'));

  return (
    <div className="flex flex-col gap-6">
      <title>{`${name ?? t('catalog.category.title')} · ${t('app.name')}`}</title>
      <Breadcrumb
        items={[{ label: t('nav.home'), to: '/' }, { label: name ?? t('common.loading') }]}
      />
      <CategoryHeader slug={slug} name={name} description={category?.description} />
      <ProductListingView
        listing={listing}
        sorts={SORTS}
        toolbarStart={
          <>
            {categories.data && categories.data.length > 1 && (
              <CategoryChips categories={categories.data} current={slug} />
            )}
            {listing.total !== undefined && (
              <p className="text-sm font-semibold text-muted-foreground">
                {t('catalog.listing.count', { count: listing.total })}
              </p>
            )}
          </>
        }
        empty={
          <div className="flex flex-col items-start gap-2 rounded-card border border-line bg-surface p-6">
            <h2 className="font-sans text-lg font-semibold text-ink">
              {t('catalog.category.emptyTitle')}
            </h2>
            <p className="text-body text-muted-foreground">{t('catalog.category.emptyText')}</p>
          </div>
        }
      />
    </div>
  );
}

/** Figma "Kategori başlığı": eyebrow, name, description and the category's photo. */
type CategoryHeaderProps = {
  slug: string;
  /** `undefined` while the category list is loading. */
  name?: string;
  description?: string;
};

function CategoryHeader({ slug, name, description }: CategoryHeaderProps) {
  const { t } = useTranslation();
  const image = categoryImage(slug);

  return (
    <section className="grid overflow-hidden rounded-card bg-cream md:grid-cols-[minmax(0,1fr)_minmax(0,460px)]">
      <div className="flex flex-col gap-2.5 p-6 md:p-8">
        <p className="eyebrow">{t('catalog.category.eyebrow')}</p>
        {name ? (
          <>
            <h1 className="text-[2.75rem] leading-[1.06] tracking-[-0.03em] text-ink md:text-page">
              {name}
            </h1>
            {description && <p className="text-body text-muted-foreground">{description}</p>}
          </>
        ) : (
          <>
            <h1 className="sr-only">{t('catalog.category.title')}</h1>
            <Skeleton className="h-14 w-1/2" />
            <Skeleton className="h-5 w-3/4" />
          </>
        )}
      </div>
      <img
        src={image.src}
        srcSet={image.srcSet}
        sizes="(min-width: 768px) 460px, 100vw"
        width={image.width}
        height={image.height}
        alt=""
        // Hidden on phones, which then do not download it.
        loading="lazy"
        className="hidden size-full object-cover md:block md:min-h-[172px]"
      />
    </section>
  );
}

/** Links to the other categories (Figma "Kategori kısayolları"); the current one is marked. */
function CategoryChips({
  categories,
  current,
}: {
  categories: CategoryResponse[];
  current: string;
}) {
  const { t } = useTranslation();
  return (
    <nav aria-label={t('catalog.category.others')}>
      <ul className="flex flex-wrap gap-3">
        {categories.map((category) => {
          const active = category.slug === current;
          return (
            <li key={category.id}>
              <Link
                to={categoryPath(category.slug)}
                aria-current={active ? 'page' : undefined}
                className={cn(
                  'inline-flex min-h-12 items-center gap-2 rounded-control border px-[18px] text-control font-semibold text-ink',
                  active ? 'border-honey bg-honey' : 'border-line bg-surface hover:border-control',
                )}
              >
                {active && <Check aria-hidden="true" className="size-4" />}
                {category.name}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
