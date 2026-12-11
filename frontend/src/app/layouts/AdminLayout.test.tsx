import { screen, within } from '@testing-library/react';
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
  });
});
