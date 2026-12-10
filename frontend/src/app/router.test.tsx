import { act, render, screen, waitFor, within } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { createMemoryRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { API, guestHandlers, signedInHandlers } from '@/test/auth';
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

const heading = (name: string) => screen.findByRole('heading', { level: 1, name });
const menu = (name: string) => screen.queryByRole('navigation', { name });

/** What the account sections load besides the profile. */
const accountDataHandlers = () => [
  http.get(`${API}/me/addresses`, () => HttpResponse.json([])),
  http.get(`${API}/locations/cities`, () => HttpResponse.json([])),
];

describe('routes', () => {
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
    await act(() => router.navigate('/ballar'));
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
    server.use(...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read'] }));
    renderAt('/admin');

    expect(await heading(tr.pages.admin.title)).toBeInTheDocument();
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
    ['/admin/urunler', tr.adminCatalog.products.title],
    ['/admin/urunler/yeni', tr.adminCatalog.productNew.title],
    ['/admin/kategoriler', tr.adminCatalog.categories.title],
  ])('opens %s in the admin layout with catalog:write', async (path, title) => {
    server.use(
      ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', 'catalog:write'] }),
    );
    renderAt(path);

    expect(await heading(title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).toBeInTheDocument();
  });

  it('shows no access on catalog admin pages without catalog:write', async () => {
    server.use(...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read'] }));
    renderAt('/admin/urunler');

    expect(await heading(tr.pages.forbidden.title)).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { name: tr.adminCatalog.products.title }),
    ).not.toBeInTheDocument();
  });

  it.each([
    ['/kategori/bal', tr.catalog.category.title],
    ['/urun/kestane-bali', tr.catalog.product.title],
    ['/arama', tr.catalog.search.title],
  ])('opens the storefront page %s in the store layout', async (path, title) => {
    server.use(...guestHandlers());
    renderAt(path);

    expect(await heading(title)).toBeInTheDocument();
    expect(menu(tr.nav.main)).toBeInTheDocument();
  });

  it.each(['/kvkk', '/mesafeli-satis'])('has a placeholder page for %s', async (path) => {
    server.use(...guestHandlers());
    renderAt(path);

    expect(
      await heading(path === '/kvkk' ? tr.pages.privacyNotice.title : tr.pages.distanceSales.title),
    ).toBeInTheDocument();
  });

  it('shows a not found page for an unknown address', async () => {
    server.use(...guestHandlers());
    renderAt('/boyle-bir-sayfa-yok');

    expect(await heading(tr.pages.notFound.title)).toBeInTheDocument();
  });
});
