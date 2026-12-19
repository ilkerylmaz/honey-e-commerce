import { ArrowUpRight } from 'lucide-react';
import { Link } from 'react-router';
import type { ProductSummaryResponse } from '@/shared/api/generated/model';
import { FavoriteButton } from '@/shared/favorites/FavoriteButton';
import { mediaUrl } from '@/shared/lib/media-url';
import { Skeleton } from '@/shared/ui/skeleton';
import { CardAction } from './CardAction';
import { ImagePlaceholder } from './ImagePlaceholder';
import { PriceTag } from './PriceTag';
import { StockBadge } from './StockBadge';

/**
 * A product in a list (Figma "Ürün kartı"): cover, category, name, price and stock badge. The name
 * is the card's only link; it stretches over the whole card, below the heart and the cart button.
 */
export function ProductCard({ product }: { product: ProductSummaryResponse }) {
  const cover = mediaUrl(product.coverImage?.url);

  return (
    <article className="relative flex h-full flex-col overflow-hidden rounded-card border border-line bg-surface transition-shadow has-[a:hover]:shadow-md">
      <div className="relative aspect-[4/3] bg-cream">
        {cover ? (
          <img
            src={cover}
            alt={product.coverImage?.altText ?? ''}
            width={800}
            height={600}
            loading="lazy"
            className="size-full object-cover"
          />
        ) : (
          <ImagePlaceholder />
        )}
        <StockBadge status={product.stockStatus} className="absolute top-3 left-3" />
        <FavoriteButton product={product} className="absolute top-2 right-2 z-[1]" />
      </div>
      <div className="flex flex-1 flex-col gap-2 p-4 md:p-5">
        <p className="text-label font-semibold tracking-[0.12em] text-muted-foreground">
          {product.category.name}
        </p>
        <h3 className="font-sans text-[1.1875rem] leading-normal font-semibold">
          <Link
            to={`/urun/${product.slug}`}
            className="text-link after:absolute after:inset-0 after:rounded-card hover:underline hover:underline-offset-4"
          >
            {product.name}
            <ArrowUpRight aria-hidden="true" className="ml-1.5 inline size-4 align-[-0.125em]" />
          </Link>
        </h3>
        <div className="mt-auto flex flex-wrap items-end justify-between gap-3 pt-1">
          <PriceTag
            price={product.priceFrom}
            compareAtPrice={product.compareAtPriceFrom}
            from={product.hasMultipleVariants}
          />
          <CardAction product={product} />
        </div>
      </div>
    </article>
  );
}

export function ProductCardSkeleton() {
  return (
    <div className="flex flex-col overflow-hidden rounded-card border border-line bg-surface">
      <Skeleton className="aspect-[4/3] rounded-none" />
      <div className="flex flex-col gap-3 p-4 md:p-5">
        <Skeleton className="h-3 w-1/3" />
        <Skeleton className="h-6 w-3/4" />
        <Skeleton className="h-7 w-1/3" />
      </div>
    </div>
  );
}
