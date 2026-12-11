import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import type { PageResponseProductSummaryResponse } from '@/shared/api/generated/model';
import { API } from './auth';

const emptyProductPage: PageResponseProductSummaryResponse = {
  content: [],
  page: { number: 0, size: 12, totalElements: 0, totalPages: 0 },
};

/**
 * Handlers are added per test with `server.use()`, which take precedence over these defaults.
 * The store header lists the categories on every store page and the home page lists the featured
 * products, so tests that don't care about them get empty answers instead of unhandled requests.
 */
export const server = setupServer(
  http.get(`${API}/categories`, () => HttpResponse.json([])),
  http.get(`${API}/products`, () => HttpResponse.json(emptyProductPage)),
);
