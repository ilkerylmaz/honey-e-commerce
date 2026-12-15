import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { createMemoryRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { beforeAll, expect, it } from 'vitest';
import { page } from '@/features/catalog/test-utils';
import tr from '@/i18n/locales/tr.json';
import { API, guestHandlers, profile } from '@/test/auth';
import { favoriteProducts, favoritesApi } from '@/test/favorites';
import { fakeJwt } from '@/test/jwt';
import { server } from '@/test/server';
import { Providers } from './providers';
import { routes } from './router';

const ID = '10000000-0000-4000-8000-000000000001';

beforeAll(async () => {
  await Promise.all([
    import('./layouts/StoreLayout'),
    import('./layouts/AuthLayout'),
    import('./layouts/AccountLayout'),
    import('@/features/catalog/pages/SearchPage'),
    import('@/features/auth/pages/LoginPage'),
    import('@/features/account/pages/FavoritesPage'),
  ]);
}, 30_000);

// Spec F3 §10, criteria 17 and 18.
it('adds the product whose heart a guest pressed after signing in, and lists it first', async () => {
  const [pine, chestnut] = favoriteProducts(2).map((product, index) =>
    index === 0 ? product : { ...product, id: ID, name: 'Kestane Balı' },
  );
  const products = [pine!, chestnut!];
  const api = favoritesApi(products, ['p1']);
  server.use(
    ...guestHandlers(),
    http.get(`${API}/products`, () => HttpResponse.json(page(products))),
    http.get(`${API}/products/filters`, () =>
      HttpResponse.json({ types: [], weights: [], packagings: [], origins: [], harvestYears: [] }),
    ),
    http.post(`${API}/auth/login`, () => HttpResponse.json({ accessToken: fakeJwt('user-a') })),
    http.get(`${API}/me`, () => HttpResponse.json(profile())),
  );
  const router = createMemoryRouter(routes, { initialEntries: ['/arama?q=bal&sort=price_asc'] });
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  );
  const user = userEvent.setup();
  const heart = { name: 'Favori: Kestane Balı' };

  await user.click(await screen.findByRole('button', heart));
  await user.type(await screen.findByLabelText(tr.auth.fields.email), 'deniz@example.com');
  await user.type(screen.getByLabelText(tr.auth.fields.password), 'kovan-bal-2026');
  await user.click(screen.getByRole('button', { name: tr.auth.login.submit }));

  await waitFor(() => expect(router.state.location.pathname).toBe('/arama'));
  expect(router.state.location.search).toBe('?q=bal&sort=price_asc');
  await waitFor(() =>
    expect(screen.getByRole('button', heart)).toHaveAttribute('aria-pressed', 'true'),
  );
  expect(api.ids).toEqual([ID, 'p1']);

  await user.click(within(screen.getByRole('banner')).getByRole('link', { name: tr.nav.account }));
  await user.click(await screen.findByRole('link', { name: tr.account.menu.favorites }));
  const list = await screen.findByRole('group', { name: tr.account.favorites.title });
  await within(list).findByText('Kestane Balı');
  expect(
    within(list)
      .getAllByRole('article')
      .map((item) => within(item).getByRole('link').textContent),
  ).toEqual(['Kestane Balı', 'Ürün 1']);
});
