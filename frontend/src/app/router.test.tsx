import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { createMemoryRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { beforeAll, beforeEach, describe, expect, it } from 'vitest';
import trAdmin from '@/i18n/locales/tr-admin.json';
import tr from '@/i18n/locales/tr.json';
import { API, guestHandlers, problem, signedInHandlers } from '@/test/auth';
import { server } from '@/test/server';
import { Providers } from './providers';
import { routes } from './router';

function renderAt(path: string, state?: unknown) {
  const router = createMemoryRouter(routes, { initialEntries: [{ pathname: path, state }] });
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  );
  return router;
}

// Lazy routes: when the whole suite runs in parallel the first import can outlast a test's 5 s.
beforeAll(async () => {
  await Promise.all([
    import('./layouts/StoreLayout'),
    import('./layouts/AccountLayout'),
    import('@/features/catalog/pages/HomePage'),
    import('@/features/catalog/pages/CategoryPage'),
    import('@/features/catalog/pages/ProductPage'),
    import('@/features/catalog/pages/SearchPage'),
  ]);
}, 30_000);

const heading = (name: string) => screen.findByRole('heading', { level: 1, name });
const menu = (name: string) => screen.queryByRole('navigation', { name });

const honey = { id: 'c1', slug: 'bal', name: 'Ballar', productCount: 2 };
const pollen = { id: 'c2', slug: 'polen', name: 'Polen', productCount: 1 };

/** What every store page loads: the header's categories, plus the catalog pages' lists. */
const catalogHandlers = () => [
  http.get(`${API}/categories`, () => HttpResponse.json([honey, pollen])),
  http.get(`${API}/products`, () =>
    HttpResponse.json({
      content: [],
      page: { number: 0, size: 12, totalElements: 0, totalPages: 0 },
    }),
  ),
  http.get(`${API}/products/filters`, () =>
    HttpResponse.json({ types: [], weights: [], packagings: [], origins: [], harvestYears: [] }),
  ),
  http.get(`${API}/products/:slug`, () =>
    HttpResponse.json({
      id: 'p1',
      slug: 'kestane-bali',
      name: 'Kestane balı',
      productType: 'HONEY',
      category: { slug: 'bal', name: 'Ballar' },
      priceFrom: '469.00',
      hasMultipleVariants: false,
      stockStatus: 'IN_STOCK',
      isFeatured: false,
      images: [],
      variants: [
        {
          id: 'v1',
          sku: 'KESTANE-450',
          weightGrams: 450,
          price: '469.00',
          stockStatus: 'IN_STOCK',
        },
      ],
    }),
  ),
];

/** What the account sections load besides the profile. */
const accountDataHandlers = () => [
  http.get(`${API}/me/addresses`, () => HttpResponse.json([])),
  http.get(`${API}/locations/cities`, () => HttpResponse.json([])),
  http.get(`${API}/orders`, () =>
    HttpResponse.json({
      content: [],
      page: { number: 0, size: 10, totalElements: 0, totalPages: 0 },
    }),
  ),
];

describe('routes', () => {
  beforeEach(() => server.use(...catalogHandlers()));

  it('renders the home page in the store layout', async () => {
    server.use(...guestHandlers());
    renderAt('/');

    expect(await heading(tr.pages.home.title)).toBeInTheDocument();
    expect(menu(tr.nav.main)).toBeInTheDocument();
  });

  it('nests the account layout inside the store layout', async () => {
    server.use(...signedInHandlers());
    renderAt('/hesabim');

    expect(await heading(tr.pages.account.title)).toBeInTheDocument();
    expect(menu(tr.nav.main)).toBeInTheDocument();
    expect(menu(tr.nav.accountMenu)).toBeInTheDocument();
  });

  it.each([
    ['/hesabim', tr.account.menu.profile, tr.account.profile.title],
    ['/hesabim/adresler', tr.account.menu.addresses, tr.account.addresses.title],
    ['/hesabim/guvenlik', tr.account.menu.security, tr.account.security.title],
    ['/hesabim/favoriler', tr.account.menu.favorites, tr.account.favorites.title],
    ['/hesabim/siparisler', tr.account.menu.orders, tr.account.orders.title],
  ])('opens %s with its menu item marked as current', async (path, item, section) => {
    server.use(...signedInHandlers(), ...accountDataHandlers());
    renderAt(path);

    expect(await screen.findByRole('heading', { level: 2, name: section })).toBeInTheDocument();
    const accountMenu = screen.getByRole('navigation', { name: tr.nav.accountMenu });
    expect(within(accountMenu).getByRole('link', { current: 'page' })).toHaveAccessibleName(item);
    expect(await within(accountMenu).findByText('Deniz Kaya')).toBeInTheDocument();
    expect(within(accountMenu).getByText('deniz@example.com')).toBeInTheDocument();
    const breadcrumb = screen.getByRole('navigation', { name: tr.nav.breadcrumb });
    expect(within(breadcrumb).getByRole('link', { name: tr.nav.home })).toHaveAttribute(
      'href',
      '/',
    );
  });

  it('keeps the orders menu item current on an order', async () => {
    server.use(
      ...signedInHandlers(),
      http.get(`${API}/orders/:number`, () => problem(404, 'RESOURCE_NOT_FOUND')),
    );
    renderAt('/hesabim/siparisler/KV-2026-000001');

    await screen.findByRole('heading', { level: 2, name: tr.account.orders.detail.notFoundTitle });
    expect(
      within(screen.getByRole('navigation', { name: tr.nav.accountMenu })).getByRole('link', {
        current: 'page',
      }),
    ).toHaveAccessibleName(tr.account.menu.orders);
  });

  it('keeps the addresses menu item current on the address form', async () => {
    server.use(...signedInHandlers(), ...accountDataHandlers());
    renderAt('/hesabim/adresler/yeni');

    await screen.findByRole('heading', { level: 2, name: tr.account.addresses.form.addTitle });
    expect(
      within(screen.getByRole('navigation', { name: tr.nav.accountMenu })).getByRole('link', {
        current: 'page',
      }),
    ).toHaveAccessibleName(tr.account.menu.addresses);
  });

  it('shows the notice another page left once, e.g. after the account was deleted', async () => {
    server.use(...guestHandlers());
    const router = renderAt('/', { notice: 'accountDeleted' });

    expect(await screen.findByText(tr.layout.notices.accountDeleted)).toBeInTheDocument();
    expect(
      screen.getByText(tr.layout.notices.accountDeleted).closest('[role=status]'),
    ).not.toBeNull();

    // Cleared from history so a reload does not repeat it, but still shown on this page.
    await waitFor(() => expect(router.state.location.state).toBeNull());
    expect(screen.getByText(tr.layout.notices.accountDeleted)).toBeInTheDocument();

    // Leaving the page drops it; coming back does not bring it back.
    await act(() => router.navigate('/sepet'));
    expect(screen.queryByText(tr.layout.notices.accountDeleted)).not.toBeInTheDocument();
    await act(() => router.navigate('/'));
    expect(await heading(tr.pages.home.title)).toBeInTheDocument();
    expect(screen.queryByText(tr.layout.notices.accountDeleted)).not.toBeInTheDocument();
  });

  it('ignores a notice it does not know', async () => {
    server.use(...guestHandlers());
    renderAt('/', { notice: 'somethingElse' });

    expect(await heading(tr.pages.home.title)).toBeInTheDocument();
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('renders login in the auth layout, without the store menu', async () => {
    server.use(...guestHandlers());
    renderAt('/giris');

    expect(await heading(tr.pages.login.title)).toBeInTheDocument();
    expect(menu(tr.nav.main)).not.toBeInTheDocument();
  });

  it('renders admin in its own layout for a user with the permission', async () => {
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read'] }),
      http.get(`${API}/admin/dashboard`, () => problem(500, 'INTERNAL_ERROR')),
    );
    renderAt('/admin');

    expect(await heading(trAdmin.adminDashboard.title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).toBeInTheDocument();
    expect(menu(tr.nav.main)).not.toBeInTheDocument();
  });

  it('shows no access on admin pages without the permission', async () => {
    server.use(...signedInHandlers());
    renderAt('/admin');

    expect(await heading(tr.pages.forbidden.title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).not.toBeInTheDocument();
  });

  it.each([
    ['/admin/urunler', trAdmin.adminCatalog.products.title],
    ['/admin/urunler/yeni', trAdmin.adminCatalog.productNew.title],
    ['/admin/kategoriler', trAdmin.adminCatalog.categories.title],
  ])('opens %s in the admin layout with catalog:write', async (path, title) => {
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'catalog:write'] }),
    );
    renderAt(path);

    expect(await heading(title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).toBeInTheDocument();
  });

  it('shows the orders to an admin with order:manage', async () => {
    const page = { number: 0, size: 20, totalElements: 0, totalPages: 0 };
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'order:manage'] }),
      http.get(`${API}/admin/orders`, () => HttpResponse.json({ content: [], page })),
    );
    renderAt('/admin/siparisler');

    expect(await heading(trAdmin.adminOrders.list.title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).toBeInTheDocument();
  });

  it.each(['/admin/siparisler', '/admin/siparisler/KV-2026-000001'])(
    'shows no access on %s without order:manage',
    async (path) => {
      server.use(
        ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'catalog:write'] }),
      );
      renderAt(path);

      expect(await heading(tr.pages.forbidden.title)).toBeInTheDocument();
    },
  );

  it('shows the accounts only to an admin with user:manage', async () => {
    const page = { number: 0, size: 20, totalElements: 0, totalPages: 0 };
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'user:manage'] }),
      http.get(`${API}/admin/users`, () => HttpResponse.json({ content: [], page })),
    );
    renderAt('/admin/uyeler');

    expect(await heading(trAdmin.adminUsers.list.title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).toBeInTheDocument();
  });

  it.each(['/admin/uyeler', '/admin/uyeler/11111111-2222-3333-4444-555555555555'])(
    'shows no access on %s without user:manage',
    async (path) => {
      server.use(
        ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'order:manage'] }),
      );
      renderAt(path);

      expect(await heading(tr.pages.forbidden.title)).toBeInTheDocument();
    },
  );

  it('shows the log only to an admin with audit:read', async () => {
    const page = { number: 0, size: 20, totalElements: 0, totalPages: 0 };
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'audit:read'] }),
      http.get(`${API}/admin/audit-logs`, () => HttpResponse.json({ content: [], page })),
    );
    renderAt('/admin/islem-kayitlari');

    expect(await heading(trAdmin.adminAudit.title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).toBeInTheDocument();
  });

  it('shows no access on the log without audit:read', async () => {
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'user:manage'] }),
    );
    renderAt('/admin/islem-kayitlari');

    expect(await heading(tr.pages.forbidden.title)).toBeInTheDocument();
  });

  it('shows the settings only to an admin with settings:write', async () => {
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'settings:write'] }),
      http.get(`${API}/admin/settings/shipping`, () =>
        HttpResponse.json({ flatFee: '49.00', freeThreshold: '750.00' }),
      ),
    );
    renderAt('/admin/ayarlar');

    expect(await heading(trAdmin.adminSettings.title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).toBeInTheDocument();
  });

  it('shows no access on the settings without settings:write', async () => {
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'catalog:write'] }),
    );
    renderAt('/admin/ayarlar');

    expect(await heading(tr.pages.forbidden.title)).toBeInTheDocument();
  });

  it('shows no access on catalog admin pages without catalog:write', async () => {
    server.use(...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read'] }));
    renderAt('/admin/urunler');

    expect(await heading(tr.pages.forbidden.title)).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { name: trAdmin.adminCatalog.products.title }),
    ).not.toBeInTheDocument();
  });

  it.each([
    ['/kategori/bal', 'Ballar'],
    ['/urun/kestane-bali', 'Kestane balı'],
    ['/arama', tr.catalog.search.title],
  ])('opens the storefront page %s in the store layout', async (path, title) => {
    server.use(...guestHandlers());
    renderAt(path);

    expect(await heading(title)).toBeInTheDocument();
    expect(menu(tr.nav.main)).toBeInTheDocument();
  });

  it.each([
    ['/hakkimizda', tr.pages.about.title],
    ['/sss', tr.pages.faq.title],
    ['/iletisim', tr.pages.contact.title],
    ['/iade-kosullari', tr.pages.returns.title],
    ['/kvkk', tr.pages.privacyNotice.title],
    ['/mesafeli-satis', tr.pages.distanceSales.title],
  ])('opens %s from the footer', async (path, title) => {
    server.use(...guestHandlers());
    const router = renderAt('/');
    const footer = await screen.findByRole('contentinfo');

    await userEvent.setup().click(within(footer).getByRole('link', { name: title }));

    expect(await heading(title)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe(path);
  });

  it.each(['/boyle-bir-sayfa-yok', '/ballar', '/ari-urunleri'])(
    'shows a not found page for %s',
    async (path) => {
      server.use(...guestHandlers());
      renderAt(path);

      expect(await heading(tr.pages.notFound.title)).toBeInTheDocument();
      const main = screen.getByRole('main');
      expect(
        within(main).getByRole('searchbox', { name: tr.catalog.searchBox.label }),
      ).toBeInTheDocument();
      expect(within(main).getByRole('link', { name: tr.nav.home })).toHaveAttribute('href', '/');
    },
  );
});

describe('store header and footer', () => {
  beforeEach(() => server.use(...catalogHandlers()));

  it('lists the categories in the main menu and marks the current one', async () => {
    server.use(...guestHandlers());
    renderAt('/kategori/polen');

    const main = await screen.findByRole('navigation', { name: tr.nav.main });
    await within(main).findByRole('link', { name: 'Polen' });
    const links = within(main).getAllByRole('link');
    expect(links.map((link) => [link.textContent, link.getAttribute('href')])).toEqual([
      [tr.nav.home, '/'],
      ['Ballar', '/kategori/bal'],
      ['Polen', '/kategori/polen'],
    ]);
    expect(within(main).getByRole('link', { current: 'page' })).toHaveAccessibleName('Polen');
  });

  it('lists the categories in the footer', async () => {
    server.use(...guestHandlers());
    renderAt('/');

    const footer = await screen.findByRole('navigation', { name: tr.nav.footer });
    expect(await within(footer).findByRole('link', { name: 'Ballar' })).toHaveAttribute(
      'href',
      '/kategori/bal',
    );
    expect(within(footer).getByRole('link', { name: 'Polen' })).toHaveAttribute(
      'href',
      '/kategori/polen',
    );
    expect(within(footer).getByRole('link', { name: tr.nav.account })).toBeInTheDocument();
  });

  it('opens the search page from the header', async () => {
    server.use(...guestHandlers());
    const router = renderAt('/');
    const header = await screen.findByRole('banner');

    await userEvent
      .setup()
      .type(
        within(header).getByRole('searchbox', { name: tr.catalog.searchBox.label }),
        'bal{Enter}',
      );

    await waitFor(() => expect(router.state.location.pathname).toBe('/arama'));
    expect(router.state.location.search).toBe('?q=bal');
    expect(await heading(tr.catalog.search.title)).toBeInTheDocument();
  });

  it('has a menu for narrow screens with the same links, which closes on navigation', async () => {
    server.use(...guestHandlers());
    const router = renderAt('/');
    const user = userEvent.setup();
    await screen.findByRole('navigation', { name: tr.nav.main });

    await user.click(screen.getByRole('button', { name: tr.nav.openMenu }));
    const dialog = await screen.findByRole('dialog', { name: tr.nav.menuTitle });
    const menu = within(dialog).getByRole('navigation', { name: tr.nav.mobileMenu });
    expect(
      within(menu)
        .getAllByRole('link')
        .map((link) => link.textContent),
    ).toEqual([
      tr.nav.home,
      'Ballar',
      'Polen',
      tr.nav.login,
      tr.nav.cart.replace('{{count}}', '0'),
    ]);

    await user.click(within(menu).getByRole('link', { name: 'Polen' }));

    await waitFor(() => expect(router.state.location.pathname).toBe('/kategori/polen'));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('offers sign-out in the narrow-screen menu when signed in', async () => {
    server.use(
      ...signedInHandlers(),
      http.post(`${API}/auth/logout`, () => new HttpResponse(null, { status: 204 })),
    );
    renderAt('/');
    const user = userEvent.setup();
    const header = await screen.findByRole('banner');
    await within(header).findByRole('link', { name: tr.nav.account });

    await user.click(screen.getByRole('button', { name: tr.nav.openMenu }));
    const dialog = await screen.findByRole('dialog', { name: tr.nav.menuTitle });
    await user.click(within(dialog).getByRole('button', { name: tr.nav.logout }));

    expect(await within(header).findByRole('link', { name: tr.nav.login })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
