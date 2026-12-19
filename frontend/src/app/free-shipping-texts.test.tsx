import { act, screen, waitFor, within } from '@testing-library/react';
import { delay, http, HttpResponse } from 'msw';
import { beforeAll, beforeEach, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { ProductDetailResponse, ShippingResponse } from '@/shared/api/generated/model';
import { API, guestHandlers, problem } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { routes } from './router';

const product: ProductDetailResponse = {
  id: 'p1',
  slug: 'kestane-bali',
  name: 'Kestane balı',
  productType: 'HONEY',
  category: { slug: 'bal', name: 'Ballar' },
  priceFrom: '469.00',
  isFeatured: false,
  hasMultipleVariants: false,
  stockStatus: 'IN_STOCK',
  images: [],
  variants: [],
};

const shippingIs = (shipping: ShippingResponse) =>
  server.use(http.get(`${API}/shipping`, () => HttpResponse.json(shipping)));

const trustStrip = () => screen.findByRole('region', { name: tr.catalog.home.trust.label });

beforeAll(async () => {
  await Promise.all([
    import('./layouts/StoreLayout'),
    import('@/features/catalog/pages/HomePage'),
    import('@/features/catalog/pages/ProductPage'),
  ]);
}, 30_000);

/** Spec F5 §9 "Vitrin", acceptance criterion 27. */
describe('the free shipping texts of the storefront', () => {
  beforeEach(() =>
    server.use(
      ...guestHandlers(),
      http.get(`${API}/products/:slug`, () => HttpResponse.json(product)),
    ),
  );

  it.each([
    [{ flatFee: '49.00', freeThreshold: '750.00' }, '₺750 ve üzeri siparişlerde'],
    [{ flatFee: '49.00', freeThreshold: '1249.90' }, '₺1.249,90 ve üzeri siparişlerde'],
    [{ flatFee: '49.00', freeThreshold: '0.00' }, 'Tüm siparişlerde'],
    [{ flatFee: '0.00', freeThreshold: '750.00' }, 'Tüm siparişlerde'],
  ])('with %o say "%s"', async (shipping, orders) => {
    shippingIs(shipping);
    const { router } = renderRoutes(routes, '/');

    expect(await screen.findByText(`${orders} ücretsiz kargo`)).toBeInTheDocument();
    expect(await within(await trustStrip()).findByText(orders)).toBeInTheDocument();

    await act(() => router.navigate('/urun/kestane-bali'));
    expect(await screen.findByText(`${orders} ücretsiz kargo.`)).toBeInTheDocument();
  });

  it('are missing if the settings cannot be loaded', async () => {
    // A 4xx answer is not retried, so the failure shows at once.
    server.use(http.get(`${API}/shipping`, () => problem(400, 'VALIDATION_FAILED')));
    const { router, queryClient } = renderRoutes(routes, '/');

    expect(within(await trustStrip()).getAllByRole('listitem')).toHaveLength(2);
    await waitFor(() =>
      expect(queryClient.getQueryState(['/api/v1/shipping'])?.status).toBe('error'),
    );
    expect(screen.queryByText(/ücretsiz kargo/i)).not.toBeInTheDocument();

    await act(() => router.navigate('/urun/kestane-bali'));
    await screen.findByRole('heading', { level: 1, name: product.name });
    expect(screen.queryByText(/ücretsiz kargo/i)).not.toBeInTheDocument();
  });

  it('promise nothing while the settings load', async () => {
    server.use(http.get(`${API}/shipping`, () => delay('infinite')));
    renderRoutes(routes, '/');

    expect(within(await trustStrip()).getAllByRole('listitem')).toHaveLength(2);
    expect(screen.queryByText(/ücretsiz kargo/i)).not.toBeInTheDocument();
  });
});
