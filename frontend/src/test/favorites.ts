import { http, HttpResponse } from 'msw';
import type { ProductSummaryResponse } from '@/shared/api/generated/model';
import { API } from './auth';
import { server } from './server';

/** `count` products with the ids and names "p1", "Ürün 1" and so on. */
export const favoriteProducts = (count: number): ProductSummaryResponse[] =>
  Array.from({ length: count }, (_, index) => ({
    id: `p${index + 1}`,
    slug: `urun-${index + 1}`,
    name: `Ürün ${index + 1}`,
    productType: 'HONEY',
    category: { slug: 'bal', name: 'Bal' },
    priceFrom: '300.00',
    hasMultipleVariants: true,
    stockStatus: 'IN_STOCK',
    isFeatured: false,
  }));

/**
 * A stand-in for the backend's favorites (spec F3 §5.4) over `products`. `ids` are the account's
 * favorites, newest first; `calls` lists the writes as "PUT p1".
 */
export function favoritesApi(products: ProductSummaryResponse[], ids: string[] = []) {
  const state = { ids, calls: [] as string[] };

  server.use(
    http.get(`${API}/me/favorites/ids`, () => HttpResponse.json(state.ids)),
    http.get(`${API}/me/favorites`, ({ request }) => {
      const params = new URL(request.url).searchParams;
      const number = Number(params.get('page') ?? 0);
      const size = Number(params.get('size') ?? 24);
      const all = state.ids.flatMap((id) => products.filter((product) => product.id === id));
      return HttpResponse.json({
        content: all.slice(number * size, (number + 1) * size),
        page: {
          number,
          size,
          totalElements: all.length,
          totalPages: Math.ceil(all.length / size),
        },
      });
    }),
    http.put(`${API}/me/favorites/:id`, ({ params }) => {
      const id = String(params.id);
      state.calls.push(`PUT ${id}`);
      state.ids = [id, ...state.ids.filter((other) => other !== id)];
      return new HttpResponse(null, { status: 204 });
    }),
    http.delete(`${API}/me/favorites/:id`, ({ params }) => {
      const id = String(params.id);
      state.calls.push(`DELETE ${id}`);
      state.ids = state.ids.filter((other) => other !== id);
      return new HttpResponse(null, { status: 204 });
    }),
  );
  return state;
}
