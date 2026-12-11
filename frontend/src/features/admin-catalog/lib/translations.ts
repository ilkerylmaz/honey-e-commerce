import type {
  AdminCategoryResponse,
  AdminProductResponse,
  CategoryTranslationResponse,
  ProductTranslationResponse,
} from '@/shared/api/generated/model';

/*
 * Content is Turkish only until phase 8 (ADR-0007): every request carries exactly `{ tr: ... }`
 * and the admin pages read the `tr` texts.
 */
export const LOCALE = 'tr';

const EMPTY_CATEGORY: CategoryTranslationResponse = { slug: '', name: '' };
const EMPTY_PRODUCT: ProductTranslationResponse = { slug: '', name: '' };

export function categoryTexts(category: AdminCategoryResponse): CategoryTranslationResponse {
  return category.translations[LOCALE] ?? EMPTY_CATEGORY;
}

export function productTexts(product: AdminProductResponse): ProductTranslationResponse {
  return product.translations[LOCALE] ?? EMPTY_PRODUCT;
}

/** An optional text for a request: empty means "none". */
export function optional(value: string): string | undefined {
  return value === '' ? undefined : value;
}
