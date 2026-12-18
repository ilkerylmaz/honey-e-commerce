import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { useAuthStore } from '@/shared/auth/auth-store';
import { signedInHandlers } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { AdminLayout } from './AdminLayout';

function renderAdmin(path: string, permissions: string[]) {
  server.use(...signedInHandlers({ roles: ['ADMIN'], permissions }));
  useAuthStore.setState({ accessToken: 'access-token', status: 'authenticated' });
  return renderRoutes(
    [
      {
        path: '/admin',
        element: <AdminLayout />,
        children: [
          { index: true, element: <h1>panel</h1> },
          { path: 'urunler', element: <h1>products</h1> },
        ],
      },
    ],
    path,
  );
}

const menu = () => screen.getByRole('navigation', { name: tr.nav.adminMenu });

describe('AdminLayout', () => {
  it('offers the catalog pages to an admin with catalog:write and marks the current one', async () => {
    renderAdmin('/admin/urunler', ['dashboard:read', 'catalog:write']);

    const products = await within(menu()).findByRole('link', {
      name: tr.adminCatalog.nav.products,
    });
    expect(products).toHaveAttribute('aria-current', 'page');
    expect(
      within(menu()).getByRole('link', { name: tr.adminCatalog.nav.categories }),
    ).toHaveAttribute('href', '/admin/kategoriler');
    expect(within(menu()).getByRole('link', { name: tr.pages.admin.title })).not.toHaveAttribute(
      'aria-current',
    );
  });

  it('hides the catalog pages from an admin without catalog:write', async () => {
    renderAdmin('/admin', ['dashboard:read']);

    expect(await within(menu()).findByRole('link', { name: tr.pages.admin.title })).toHaveAttribute(
      'aria-current',
      'page',
    );
    // The profile has arrived once the panel link is there; the catalog links stay away.
    expect(within(menu()).queryByRole('link', { name: tr.adminCatalog.nav.products })).toBeNull();
    expect(within(menu()).queryByRole('link', { name: tr.adminCatalog.nav.categories })).toBeNull();
    expect(within(menu()).queryByRole('link', { name: tr.adminOrders.nav })).toBeNull();
    expect(within(menu()).queryByRole('link', { name: tr.adminUsers.nav })).toBeNull();
  });

  it('offers the orders to an admin with order:manage', async () => {
    renderAdmin('/admin/urunler', ['dashboard:read', 'order:manage']);

    expect(await within(menu()).findByRole('link', { name: tr.adminOrders.nav })).toHaveAttribute(
      'href',
      '/admin/siparisler',
    );
    // /admin only leads to the orders for now.
    expect(within(menu()).queryByRole('link', { name: tr.pages.admin.title })).toBeNull();
  });

  it('offers the accounts to an admin with user:manage', async () => {
    renderAdmin('/admin', ['dashboard:read', 'user:manage']);

    expect(await within(menu()).findByRole('link', { name: tr.adminUsers.nav })).toHaveAttribute(
      'href',
      '/admin/uyeler',
    );
  });

  it('opens the same menu in a drawer, which closes after a choice', async () => {
    const user = userEvent.setup();
    renderAdmin('/admin', ['dashboard:read', 'catalog:write']);
    await within(menu()).findByRole('link', { name: tr.adminCatalog.nav.products });

    await user.click(screen.getByRole('button', { name: tr.nav.openMenu }));
    const drawer = await screen.findByRole('dialog', { name: tr.nav.admin });
    await user.click(within(drawer).getByRole('link', { name: tr.adminCatalog.nav.products }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(screen.getByRole('heading', { name: 'products' })).toBeInTheDocument();
  });
});
