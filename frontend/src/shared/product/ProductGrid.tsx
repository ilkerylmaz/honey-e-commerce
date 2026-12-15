import { useTranslation } from 'react-i18next';
import type { ProductSummaryResponse } from '@/shared/api/generated/model';
import { cn } from '@/shared/lib/utils';
import { ProductCard, ProductCardSkeleton } from './ProductCard';

const gridClass = 'grid gap-4 sm:grid-cols-2 lg:grid-cols-3';

type ProductGridProps = {
  products: ProductSummaryResponse[];
  /** Four columns on wide screens, as in the home page's "Kovan seçkisi". */
  wide?: boolean;
  className?: string;
};

export function ProductGrid({ products, wide = false, className }: ProductGridProps) {
  return (
    <ul className={cn(gridClass, wide && 'xl:grid-cols-4', className)}>
      {products.map((product) => (
        <li key={product.id}>
          <ProductCard product={product} />
        </li>
      ))}
    </ul>
  );
}

/** Placeholder cards while the first page loads. */
export function ProductGridSkeleton({
  count,
  wide = false,
  className,
}: Omit<ProductGridProps, 'products'> & { count: number }) {
  const { t } = useTranslation();
  return (
    <div aria-busy="true" className={cn(gridClass, wide && 'xl:grid-cols-4', className)}>
      <span className="sr-only">{t('catalog.listing.loading')}</span>
      {Array.from({ length: count }, (_, index) => (
        <ProductCardSkeleton key={index} />
      ))}
    </div>
  );
}
