import type { QueryClient } from '@tanstack/react-query';
import { getAdminGetProductQueryKey } from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import type {
  AdminProductResponse,
  AdminVariantResponse,
  VariantCreateRequest,
} from '@/shared/api/generated/model';
import type { NewVariantOutput, VariantUpdateInput } from '../schemas';
import { toApiPrice, toInputPrice } from '@/shared/lib/price';

export const VARIANT_FIELDS = [
  'sku',
  'weightGrams',
  'volumeMl',
  'packaging',
  'price',
  'compareAtPrice',
  'stockQuantity',
  'lowStockThreshold',
] as const;
export type VariantFieldName = (typeof VARIANT_FIELDS)[number];

/** The backend sends an empty optional field as `null` (the generated types say `undefined`). */
const text = (value: number | null | undefined) => (value == null ? '' : String(value));

/** A saved variant as the row form holds it. */
export function toVariantValues(variant: AdminVariantResponse): VariantUpdateInput {
  return {
    sku: variant.sku,
    weightGrams: text(variant.weightGrams),
    volumeMl: text(variant.volumeMl),
    packaging: variant.packaging ?? '',
    price: toInputPrice(variant.price),
    compareAtPrice: toInputPrice(variant.compareAtPrice),
    lowStockThreshold: String(variant.lowStockThreshold),
    isActive: variant.isActive,
  };
}

/** The size, packaging and price fields both variant requests share. */
export function variantBody(values: Omit<NewVariantOutput, 'stockQuantity'>) {
  return {
    sku: values.sku,
    weightGrams: values.weightGrams,
    volumeMl: values.volumeMl,
    packaging: values.packaging,
    price: toApiPrice(values.price),
    compareAtPrice: values.compareAtPrice === '' ? undefined : toApiPrice(values.compareAtPrice),
    lowStockThreshold: values.lowStockThreshold,
  };
}

export function toVariantCreate(values: NewVariantOutput, sortOrder: number): VariantCreateRequest {
  return { ...variantBody(values), stockQuantity: values.stockQuantity, sortOrder };
}

export function sortedVariants(product: AdminProductResponse): AdminVariantResponse[] {
  return [...product.variants].sort((a, b) => a.sortOrder - b.sortOrder);
}

/** Changes the cached product in place of a refetch: later requests use the versions it holds. */
export function updateCachedProduct(
  queryClient: QueryClient,
  productId: string,
  update: (product: AdminProductResponse) => AdminProductResponse,
) {
  queryClient.setQueryData<AdminProductResponse>(getAdminGetProductQueryKey(productId), (old) =>
    old ? update(old) : old,
  );
}

export function replaceCachedVariant(
  queryClient: QueryClient,
  productId: string,
  variant: AdminVariantResponse,
) {
  updateCachedProduct(queryClient, productId, (product) => ({
    ...product,
    variants: product.variants.map((old) => (old.id === variant.id ? variant : old)),
  }));
}
