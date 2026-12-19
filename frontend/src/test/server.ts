import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import type {
  CartResponse,
  PageResponseProductSummaryResponse,
} from '@/shared/api/generated/model';
import { API } from './auth';

const emptyProductPage: PageResponseProductSummaryResponse = {
  content: [],
  page: { number: 0, size: 12, totalElements: 0, totalPages: 0 },
};

const emptyCart: CartResponse = {
  lines: [],
  notices: [],
  summary: {
    itemCount: 0,
    subtotal: '0.00',
    shippingFee: '0.00',
    total: '0.00',
    freeShippingThreshold: '750.00',
    freeShippingRemaining: '750.00',
  },
};

/**
 * Handlers are added per test with `server.use()`, which take precedence over these defaults.
 * The store header lists the categories and names the free shipping threshold on every store page,
 * the home page lists the featured products; a signed-in customer's header also reads the cart, and
 * the hearts the favorites. So tests that don't care about them get empty answers instead of unhandled requests.
 */
export const server = setupServer(
  http.get(`${API}/categories`, () => HttpResponse.json([])),
  http.get(`${API}/products`, () => HttpResponse.json(emptyProductPage)),
  http.get(`${API}/shipping`, () =>
    HttpResponse.json({ flatFee: '49.00', freeThreshold: '750.00' }),
  ),
  http.get(`${API}/cart`, () => HttpResponse.json(emptyCart)),
  http.get(`${API}/me/favorites`, () => HttpResponse.json(emptyProductPage)),
  http.get(`${API}/me/favorites/ids`, () => HttpResponse.json([])),
);
