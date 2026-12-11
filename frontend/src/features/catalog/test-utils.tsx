import { http, HttpResponse } from 'msw';
import { useLocation } from 'react-router';
import type {
  CategoryResponse,
  PageResponseProductSummaryResponse,
  ProductDetailResponse,
  ProductFiltersResponse,
  ProductSummaryResponse,
  VariantResponse,
} from '@/shared/api/generated/model';
import { API } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { catalogRoutes } from './routes';

export const honey: CategoryResponse = {
  id: 'c1',
  slug: 'bal',
  name: 'Ballar',
  description: 'Yayla çiçek balının hafif tadından kestane balının yoğun aromasına.',
  productCount: 14,
};

export const beeProducts: CategoryResponse = {
  id: 'c2',
  slug: 'ari-urunleri',
  name: 'Arı ürünleri',
  description: 'Polen ve propolis',
  productCount: 3,
};

export function summary(overrides: Partial<ProductSummaryResponse> = {}): ProductSummaryResponse {
  return {
    id: 'p1',
    slug: 'yayla-cicek-bali',
    name: 'Yayla çiçek balı',
    shortDescription: 'Hafif çiçeksi bir bal.',
    productType: 'HONEY',
    category: { slug: honey.slug, name: honey.name },
    coverImage: { url: 'https://cdn.example.com/products/p1/cover.webp', altText: 'Kavanoz' },
    priceFrom: '389.00',
    hasMultipleVariants: false,
    stockStatus: 'IN_STOCK',
    isFeatured: true,
    ...overrides,
  };
}

/** `count` products named "Ürün 1", "Ürün 2"…, starting at `from`. */
export function products(count: number, from = 1): ProductSummaryResponse[] {
  return Array.from({ length: count }, (_, index) => {
    const n = from + index;
    return summary({ id: `p${n}`, slug: `urun-${n}`, name: `Ürün ${n}` });
  });
}

export function page(
  content: ProductSummaryResponse[],
  meta: Partial<PageResponseProductSummaryResponse['page']> = {},
): PageResponseProductSummaryResponse {
  return {
    content,
    page: { number: 0, size: 12, totalElements: content.length, totalPages: 1, ...meta },
  };
}

export const noFilters: ProductFiltersResponse = {
  types: [],
  weights: [],
  packagings: [],
  origins: [],
  harvestYears: [],
};

export function variant(overrides: Partial<VariantResponse> = {}): VariantResponse {
  return {
    id: 'v1',
    sku: 'BAL-YAYLA-450',
    weightGrams: 450,
    packaging: 'GLASS',
    price: '389.00',
    stockStatus: 'IN_STOCK',
    ...overrides,
  };
}

export function detail(overrides: Partial<ProductDetailResponse> = {}): ProductDetailResponse {
  return {
    ...summary(),
    description: 'Erzurum yaylalarından **açık altın** renkli bir bal.',
    images: [
      {
        id: 'i1',
        url: 'https://cdn.example.com/products/p1/1.webp',
        altText: 'Kavanoz önden',
        sortOrder: 0,
      },
    ],
    variants: [variant()],
    ...overrides,
  };
}

/** Records every product list request's query, to check what the page asked for. */
type Answer<T> = T | Response | Promise<T | Response>;

export function productsApi(answer: (url: URL) => Answer<PageResponseProductSummaryResponse>) {
  const requests: URLSearchParams[] = [];
  server.use(
    http.get(`${API}/products`, async ({ request }) => {
      const url = new URL(request.url);
      requests.push(url.searchParams);
      const result = await answer(url);
      return result instanceof Response ? result : HttpResponse.json(result);
    }),
  );
  return requests;
}

export function filtersApi(answer: ProductFiltersResponse = noFilters) {
  const requests: URLSearchParams[] = [];
  server.use(
    http.get(`${API}/products/filters`, ({ request }) => {
      requests.push(new URL(request.url).searchParams);
      return HttpResponse.json(answer);
    }),
  );
  return requests;
}

export function categoriesApi(categories: CategoryResponse[] = [honey, beeProducts]) {
  server.use(http.get(`${API}/categories`, () => HttpResponse.json(categories)));
}

/** Shows where a link or form led, for pages outside the catalog. */
function Elsewhere() {
  const location = useLocation();
  return <p data-testid="elsewhere">{`${location.pathname}${location.search}`}</p>;
}

/** Renders the catalog pages at `path` without the app's layouts. */
export function renderCatalog(path: string) {
  return renderRoutes(
    [
      { path: '/', children: catalogRoutes },
      { path: '*', element: <Elsewhere /> },
    ],
    path,
  );
}

/**
 * Loads the lazy page modules up front. Run in `beforeAll` with a generous timeout: when the whole
 * suite runs in parallel, the first import can take longer than a test's own 5 s.
 */
export async function preloadCatalogPages() {
  await Promise.all([
    import('./pages/HomePage'),
    import('./pages/CategoryPage'),
    import('./pages/ProductPage'),
    import('./pages/SearchPage'),
  ]);
}
