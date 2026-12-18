import type { UserEvent } from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { useLocation } from 'react-router';
import type {
  AdminCategoryResponse,
  AdminImageResponse,
  AdminProductResponse,
  AdminProductSummaryResponse,
  AdminVariantResponse,
} from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, signedInHandlers } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { adminCatalogRoutes } from './routes';

/** Stands in for pages outside this feature. */
function Elsewhere({ name }: { name: string }) {
  const { pathname } = useLocation();
  return (
    <>
      <h1>{name}</h1>
      <p data-testid="pathname">{pathname}</p>
    </>
  );
}

/**
 * Renders the catalog admin pages for a signed-in admin with `catalog:write`, without the app's
 * layouts and guards (router.test.tsx covers those).
 */
export function renderAdminCatalog(path: string, permissions: string[] = []) {
  server.use(
    ...signedInHandlers({
      roles: ['ADMIN'],
      permissions: ['dashboard:read', 'catalog:write', ...permissions],
    }),
  );
  useAuthStore.setState({ accessToken: 'access-token', status: 'authenticated' });
  return renderRoutes(
    [
      { path: '/admin', children: adminCatalogRoutes },
      { path: '*', element: <Elsewhere name="other page" /> },
    ],
    path,
  );
}

export const ADMIN_API = `${API}/admin`;

/**
 * A response as the backend sends it: Jackson writes an empty optional field as `null`, while
 * the generated types (from OpenAPI) only say the field may be missing. Fixtures use this shape
 * so the pages are tested against what really arrives.
 */
type Wire<T> = T extends readonly (infer U)[]
  ? Wire<U>[]
  : T extends object
    ? {
        [K in keyof T]: undefined extends T[K]
          ? Wire<Exclude<T[K], undefined>> | null | undefined
          : Wire<T[K]>;
      }
    : T;

/** The one place the null-carrying wire shape is handed to code typed by the generated models. */
const fromWire = <T,>(value: Wire<T>): T => value as unknown as T;

export function category(overrides: Partial<Wire<AdminCategoryResponse>> = {}) {
  return fromWire<AdminCategoryResponse>({
    id: 'c1',
    sortOrder: 0,
    isActive: true,
    productCount: 0,
    translations: { tr: { slug: 'bal', name: 'Bal', description: 'Çiçek ve salgı balları' } },
    version: 0,
    updatedAt: '2026-12-01T10:00:00Z',
    ...overrides,
  });
}

export function variant(overrides: Partial<Wire<AdminVariantResponse>> = {}) {
  return fromWire<AdminVariantResponse>({
    id: 'v1',
    sku: 'BAL-KST-250',
    weightGrams: 250,
    volumeMl: null,
    packaging: 'GLASS',
    price: '349.90',
    compareAtPrice: null,
    stockQuantity: 12,
    lowStockThreshold: 5,
    stockStatus: 'IN_STOCK',
    isActive: true,
    sortOrder: 0,
    version: 3,
    ...overrides,
  });
}

export function image(overrides: Partial<Wire<AdminImageResponse>> = {}) {
  return fromWire<AdminImageResponse>({
    id: 'i1',
    url: 'http://localhost:8080/media/products/p1/i1.jpg',
    altText: 'Kavanozda kestane balı',
    sortOrder: 0,
    ...overrides,
  });
}

export function product(overrides: Partial<Wire<AdminProductResponse>> = {}) {
  return fromWire<AdminProductResponse>({
    id: 'p1',
    categoryId: 'c1',
    productType: 'HONEY',
    taxRate: 1,
    originRegion: 'Zonguldak',
    harvestYear: 2026,
    isActive: false,
    isFeatured: false,
    translations: {
      tr: {
        slug: 'kestane-bali',
        name: 'Kestane Balı',
        shortDescription: 'Koyu ve hafif acı',
        description: 'Karadeniz ormanlarından.',
        usageWarnings: null,
        storageInfo: null,
      },
    },
    variants: [variant()],
    images: [],
    version: 7,
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    ...overrides,
  });
}

export function summary(overrides: Partial<Wire<AdminProductSummaryResponse>> = {}) {
  return fromWire<AdminProductSummaryResponse>({
    id: 'p1',
    name: 'Kestane Balı',
    slug: 'kestane-bali',
    productType: 'HONEY',
    categoryId: 'c1',
    categoryName: 'Bal',
    isActive: true,
    isFeatured: false,
    variantCount: 2,
    totalStock: 40,
    outOfStockVariantCount: 0,
    coverImage: null,
    updatedAt: '2026-12-01T10:00:00Z',
    version: 4,
    ...overrides,
  });
}

export function page<T>(content: T[], totalPages = 1) {
  return {
    content,
    page: { number: 0, size: 20, totalElements: content.length, totalPages },
  };
}

/** GET /admin/categories answers with the given list. */
export function categoriesApi(list: AdminCategoryResponse[] = [category()]) {
  server.use(http.get(`${ADMIN_API}/categories`, () => HttpResponse.json(list)));
}

/** GET /admin/products/{id} answers with the given product. */
export function productApi(value: AdminProductResponse) {
  server.use(http.get(`${ADMIN_API}/products/${value.id}`, () => HttpResponse.json(value)));
}

/** A `400 VALIDATION_FAILED` with field errors. */
export function validationFailed(errors: { field: string; code: string }[]) {
  return HttpResponse.json(
    { status: 400, code: 'VALIDATION_FAILED', errors },
    { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

/**
 * Replaces a field's value with one paste: a single input event instead of one per character.
 * For values whose keystrokes do not matter; `user.type` stays where they do (slug suggestions).
 */
export async function fill(user: UserEvent, element: HTMLElement, value: string) {
  await user.clear(element);
  if (value !== '') {
    await user.paste(value);
  }
}
