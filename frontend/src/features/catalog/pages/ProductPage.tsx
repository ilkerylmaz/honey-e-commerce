import { ArrowLeft, TriangleAlert } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { useGetProduct } from '@/shared/api/generated/endpoints/catalog/catalog';
import type {
  ImageResponse,
  ProductDetailResponse,
  VariantResponse,
} from '@/shared/api/generated/model';
import { FavoriteButton } from '@/shared/favorites/FavoriteButton';
import { cn } from '@/shared/lib/utils';
import { variantLabel } from '@/shared/lib/variant-label';
import { useFreeShipping } from '@/shared/shipping/use-free-shipping';
import { Skeleton } from '@/shared/ui/skeleton';
import { NotFoundNotice } from '../components/NotFoundNotice';
import { LoadError } from '@/shared/ui/load-error';
import { PriceTag } from '@/shared/product/PriceTag';
import { ProductDescription } from '../components/ProductDescription';
import { ProductGallery } from '../components/ProductGallery';
import { PurchaseControls } from '../components/PurchaseControls';
import { VariantSelector } from '../components/VariantSelector';
import { categoryPath } from '../use-category-links';

/** `/urun/:slug`: the product detail (spec F2 §9 "Detay"). */
export function ProductPage() {
  const { t } = useTranslation();
  const { slug = '' } = useParams();
  const product = useGetProduct(slug);

  if (product.isPending) {
    return <ProductSkeleton />;
  }
  if (product.isError) {
    if (product.error instanceof ApiError && product.error.status === 404) {
      return <NotFoundNotice text={t('catalog.notFound')} />;
    }
    return (
      <>
        <title>{`${t('catalog.product.title')} · ${t('app.name')}`}</title>
        <h1 className="sr-only">{t('catalog.product.title')}</h1>
        <LoadError
          title={t('catalog.product.loadFailed')}
          error={product.error}
          onRetry={() => void product.refetch()}
        />
      </>
    );
  }
  // Keyed so another product starts with its own variant and image.
  return <ProductView key={product.data.id} product={product.data} />;
}

/** The variant shown first: the first one in stock, else the first one. */
function initialVariant(variants: VariantResponse[]): VariantResponse | undefined {
  return variants.find((variant) => variant.stockStatus !== 'OUT_OF_STOCK') ?? variants[0];
}

function galleryImages(product: ProductDetailResponse): ImageResponse[] {
  if (product.images.length > 0 || !product.coverImage) {
    return product.images;
  }
  return [{ id: 'cover', sortOrder: 0, ...product.coverImage }];
}

const hasText = (value: string | undefined): value is string => !!value && value.trim() !== '';

function ProductView({ product }: { product: ProductDetailResponse }) {
  const { t } = useTranslation();
  const freeShipping = useFreeShipping();
  const [variantId, setVariantId] = useState(() => initialVariant(product.variants)?.id ?? '');
  const variant = product.variants.find((item) => item.id === variantId);
  const stock = variant?.stockStatus ?? product.stockStatus;
  const size = variant && variantLabel({ ...variant, packaging: undefined }, t);

  const facts = [
    { label: t('catalog.product.origin'), value: product.originRegion },
    { label: t('catalog.product.harvestYear'), value: product.harvestYear?.toString() },
    { label: t('catalog.product.netQuantity'), value: size },
    { label: t('catalog.product.type'), value: t(`product.type.${product.productType}`) },
  ].filter((fact): fact is { label: string; value: string } => hasText(fact.value));

  return (
    <div className="flex flex-col gap-6">
      <title>{`${product.name} · ${t('app.name')}`}</title>
      <nav aria-label={t('nav.breadcrumb')}>
        <ol className="flex flex-wrap items-center gap-2 text-sm">
          <li className="flex items-center gap-2">
            <Link
              to={categoryPath(product.category.slug)}
              className="link-text inline-flex items-center gap-1"
            >
              <ArrowLeft aria-hidden="true" className="size-4" />
              {product.category.name}
            </Link>
            <span aria-hidden="true" className="text-muted-foreground">
              /
            </span>
          </li>
          <li>
            <span aria-current="page" className="text-muted-foreground">
              {product.name}
            </span>
          </li>
        </ol>
      </nav>

      <div className="grid gap-8 md:grid-cols-2 lg:grid-cols-[minmax(0,680px)_minmax(0,1fr)] lg:gap-12">
        <ProductGallery images={galleryImages(product)} name={product.name} />

        <div className="flex min-w-0 flex-col gap-3.5">
          <p className="eyebrow">
            {[product.category.name, product.originRegion].filter(hasText).join(' / ')}
          </p>
          <div className="flex items-start justify-between gap-4">
            <h1 className="min-w-0 text-[2.75rem] leading-[1.06] tracking-[-0.03em] break-words text-ink md:text-page">
              {product.name}
            </h1>
            <FavoriteButton product={product} className="mt-1 size-12" />
          </div>
          {hasText(product.shortDescription) && (
            <p className="text-body text-muted-foreground">{product.shortDescription}</p>
          )}

          {variant && (
            <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1" aria-live="polite">
              <PriceTag
                price={variant.price}
                compareAtPrice={variant.compareAtPrice}
                size="detail"
              />
              <p className="text-control text-muted-foreground">
                {t('catalog.product.perSize', { size: variantLabel(variant, t) })}
              </p>
            </div>
          )}
          <p
            className={cn(
              'text-sm font-semibold',
              stock === 'OUT_OF_STOCK'
                ? 'text-danger'
                : stock === 'LOW_STOCK'
                  ? 'text-link'
                  : 'text-forest',
            )}
            aria-live="polite"
          >
            {t(`product.stockStatus.${stock}`)}
          </p>

          {product.variants.length > 1 && (
            <VariantSelector
              variants={product.variants}
              value={variantId}
              onChange={setVariantId}
            />
          )}

          <PurchaseControls variantId={variantId} soldOut={stock === 'OUT_OF_STOCK' || !variant} />
          {freeShipping.orders && (
            <p className="text-sm text-muted-foreground">
              {t('catalog.product.freeShipping', { orders: freeShipping.orders })}
            </p>
          )}

          {facts.length > 0 && (
            <>
              <hr className="border-line" />
              <dl className="grid grid-cols-2 gap-x-8 gap-y-3 sm:grid-cols-3">
                {facts.map((fact) => (
                  <div key={fact.label} className="flex flex-col gap-1">
                    <dt className="text-[0.8125rem] font-semibold text-muted-foreground">
                      {fact.label}
                    </dt>
                    <dd className="text-control text-ink">{fact.value}</dd>
                  </div>
                ))}
              </dl>
            </>
          )}

          {hasText(product.usageWarnings) && (
            <section
              aria-labelledby="product-warnings"
              className="mt-2 flex gap-3 rounded-control border border-honey bg-honey/15 p-4"
            >
              <TriangleAlert aria-hidden="true" className="mt-0.5 size-5 shrink-0 text-link" />
              <div className="flex flex-col gap-1">
                <h2 id="product-warnings" className="font-sans text-control font-semibold text-ink">
                  {t('catalog.product.warnings')}
                </h2>
                <p className="text-sm whitespace-pre-line text-ink">{product.usageWarnings}</p>
              </div>
            </section>
          )}

          {hasText(product.storageInfo) && (
            <section aria-labelledby="product-storage" className="flex flex-col gap-1">
              <h2 id="product-storage" className="font-sans text-control font-semibold text-ink">
                {t('catalog.product.storage')}
              </h2>
              <p className="text-sm whitespace-pre-line text-muted-foreground">
                {product.storageInfo}
              </p>
            </section>
          )}
        </div>
      </div>

      {hasText(product.description) && (
        <section
          aria-labelledby="product-description"
          className="flex flex-col gap-4 border-t border-line pt-8"
        >
          <h2
            id="product-description"
            className="text-[2rem] leading-[1.07] tracking-[-0.02em] text-ink"
          >
            {t('catalog.product.description')}
          </h2>
          <ProductDescription source={product.description} />
        </section>
      )}
    </div>
  );
}

function ProductSkeleton() {
  const { t } = useTranslation();
  return (
    <div
      aria-busy="true"
      className="grid gap-8 md:grid-cols-2 lg:grid-cols-[minmax(0,680px)_minmax(0,1fr)] lg:gap-12"
    >
      <span className="sr-only">{t('common.loading')}</span>
      <Skeleton className="aspect-[4/3] rounded-card" />
      <div className="flex flex-col gap-4">
        <Skeleton className="h-4 w-1/3" />
        <Skeleton className="h-14 w-3/4" />
        <Skeleton className="h-5 w-full" />
        <Skeleton className="h-8 w-1/4" />
        <Skeleton className="h-12 w-1/2" />
      </div>
    </div>
  );
}
