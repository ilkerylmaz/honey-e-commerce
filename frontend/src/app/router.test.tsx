import { render, screen } from '@testing-library/react';
import { createMemoryRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { Providers } from './providers';
import { routes } from './router';

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  );
}

const heading = (name: string) => screen.findByRole('heading', { level: 1, name });
const menu = (name: string) => screen.queryByRole('navigation', { name });

describe('routes', () => {
  it('renders the home page in the store layout', async () => {
    renderAt('/');

    expect(await heading(tr.pages.home.title)).toBeInTheDocument();
    expect(menu(tr.nav.main)).toBeInTheDocument();
  });

  it('nests the account layout inside the store layout', async () => {
    renderAt('/hesabim');

    expect(await heading(tr.pages.account.title)).toBeInTheDocument();
    expect(menu(tr.nav.main)).toBeInTheDocument();
    expect(menu(tr.nav.accountMenu)).toBeInTheDocument();
  });

  it('renders login in the auth layout, without the store menu', async () => {
    renderAt('/giris');

    expect(await heading(tr.pages.login.title)).toBeInTheDocument();
    expect(menu(tr.nav.main)).not.toBeInTheDocument();
  });

  it('renders admin in its own layout', async () => {
    renderAt('/admin');

    expect(await heading(tr.pages.admin.title)).toBeInTheDocument();
    expect(menu(tr.nav.adminMenu)).toBeInTheDocument();
    expect(menu(tr.nav.main)).not.toBeInTheDocument();
  });

  it('shows a not found page for an unknown address', async () => {
    renderAt('/boyle-bir-sayfa-yok');

    expect(await heading(tr.pages.notFound.title)).toBeInTheDocument();
  });
});
