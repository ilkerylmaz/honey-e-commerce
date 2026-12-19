import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { createMemoryRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { describe, expect, it } from 'vitest';
import trAdmin from '@/i18n/locales/tr-admin.json';
import tr from '@/i18n/locales/tr.json';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, guestHandlers, problem, profile, signedInHandlers } from '@/test/auth';
import { fakeJwt } from '@/test/jwt';
import { server } from '@/test/server';
import { Providers } from './providers';
import { routes } from './router';

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  );
  return router;
}

const heading = (name: string) => screen.findByRole('heading', { level: 1, name });

describe('auth guards and session start-up', () => {
  it('sends a guest from a protected page to login and back after signing in', async () => {
    server.use(
      ...guestHandlers(),
      http.post(`${API}/auth/login`, () => HttpResponse.json({ accessToken: 'new-token' })),
      http.get(`${API}/me`, () => HttpResponse.json(profile())),
    );
    const router = renderAt('/hesabim');

    expect(await heading(tr.auth.login.title)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/giris');
    expect(new URLSearchParams(router.state.location.search).get('next')).toBe('/hesabim');

    const user = userEvent.setup();
    await user.type(screen.getByLabelText(tr.auth.fields.email), 'deniz@example.com');
    await user.type(screen.getByLabelText(tr.auth.fields.password), 'kovan-bal-2026');
    await user.click(screen.getByRole('button', { name: tr.auth.login.submit }));

    expect(await heading(tr.pages.account.title)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/hesabim');
  });

  // Spec F2 §9: the catalog admin pages are guarded too; a guest is sent to login, not shown them.
  it.each(['/admin/urunler', '/admin/urunler/yeni', '/admin/kategoriler'])(
    'sends a guest from the catalog admin page %s to login',
    async (path) => {
      server.use(...guestHandlers());
      const router = renderAt(path);

      expect(await heading(tr.auth.login.title)).toBeInTheDocument();
      expect(router.state.location.pathname).toBe('/giris');
      expect(new URLSearchParams(router.state.location.search).get('next')).toBe(path);
      expect(
        screen.queryByRole('heading', { name: trAdmin.adminCatalog.products.title }),
      ).not.toBeInTheDocument();
    },
  );

  it('waits for the start-up refresh before deciding, then opens the protected page', async () => {
    let release: () => void = () => {};
    const refreshed = new Promise<void>((resolve) => {
      release = resolve;
    });
    server.use(
      http.post(`${API}/auth/refresh`, async () => {
        await refreshed;
        return HttpResponse.json({ accessToken: 'restored-token' });
      }),
      http.get(`${API}/me`, () => HttpResponse.json(profile())),
    );
    const router = renderAt('/hesabim');

    expect(await screen.findByRole('status')).toHaveTextContent(tr.common.loading);
    expect(router.state.location.pathname).toBe('/hesabim');

    await act(async () => {
      release();
      await delay(10);
    });

    expect(await heading(tr.pages.account.title)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/hesabim');
  });

  it('sends a signed-in user away from the login page', async () => {
    server.use(...signedInHandlers());
    const router = renderAt('/giris');

    expect(await heading(tr.pages.account.title)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/hesabim');
  });

  it('signs out from the header', async () => {
    server.use(
      ...signedInHandlers(),
      http.post(`${API}/auth/logout`, () => new HttpResponse(null, { status: 204 })),
    );
    const router = renderAt('/hesabim');
    await heading(tr.pages.account.title);
    const header = screen.getByRole('banner');

    await userEvent.setup().click(within(header).getByRole('button', { name: tr.nav.logout }));

    expect(await heading(tr.pages.home.title)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
    expect(useAuthStore.getState().status).toBe('anonymous');
    expect(within(header).getByRole('link', { name: tr.nav.login })).toBeInTheDocument();
  });
});

describe('session that ends while the page is open', () => {
  it('signs out and sends the user to login, back to the page afterwards, when the refresh is refused', async () => {
    let refreshes = 0;
    server.use(
      http.post(`${API}/auth/refresh`, () => {
        refreshes += 1;
        return refreshes === 1
          ? HttpResponse.json({ accessToken: 'restored-token', expiresIn: 900 })
          : problem(401, 'AUTH_REFRESH_INVALID');
      }),
      // The access token has expired and the refresh token is gone (revoked or past its 90 days).
      http.get(`${API}/me`, () => problem(401, 'AUTH_UNAUTHENTICATED')),
    );
    const router = renderAt('/hesabim');

    expect(await heading(tr.auth.login.title)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/giris');
    expect(new URLSearchParams(router.state.location.search).get('next')).toBe('/hesabim');
    expect(useAuthStore.getState().status).toBe('anonymous');
    expect(refreshes).toBe(2);
  });
});

describe('signing out on every device', () => {
  it('lands on the plain login page with a notice, whatever the guard does', async () => {
    server.use(
      ...signedInHandlers(),
      http.post(`${API}/auth/logout-all`, () => new HttpResponse(null, { status: 204 })),
    );
    const router = renderAt('/hesabim/guvenlik');
    await screen.findByRole('heading', { level: 2, name: tr.account.security.title });

    await userEvent
      .setup()
      .click(screen.getByRole('button', { name: tr.account.security.logoutAll.submit }));

    expect(await screen.findByText(tr.auth.login.signedOutEverywhere)).toBeInTheDocument();
    expect(await heading(tr.auth.login.title)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/giris');
    expect(router.state.location.search).toBe('');
    expect(useAuthStore.getState().status).toBe('anonymous');
    // Shown once: the history entry no longer carries it, so a reload shows the plain form.
    await waitFor(() => expect(router.state.location.state).toBeNull());
    expect(screen.getByText(tr.auth.login.signedOutEverywhere)).toBeInTheDocument();
  });
});

describe('sign-out that does not reach the server', () => {
  it('says so and retries until the server confirms', async () => {
    let attempts = 0;
    server.use(
      ...signedInHandlers(),
      http.post(`${API}/auth/logout`, () => {
        attempts += 1;
        return attempts === 1 ? HttpResponse.error() : new HttpResponse(null, { status: 204 });
      }),
    );
    renderAt('/hesabim');
    await heading(tr.pages.account.title);
    const user = userEvent.setup();

    await user.click(
      within(screen.getByRole('navigation', { name: tr.nav.accountMenu })).getByRole('button', {
        name: tr.nav.logout,
      }),
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.nav.logoutFailed);
    expect(useAuthStore.getState().status).toBe('anonymous');
    expect(sessionStorage.getItem('kovan-skip-restore')).toBe('1');

    await user.click(
      within(screen.getByRole('alert')).getByRole('button', { name: tr.common.retry }),
    );

    await act(() => delay(20));
    expect(screen.queryByText(tr.nav.logoutFailed)).not.toBeInTheDocument();
    expect(attempts).toBe(2);
  });
});

describe('switching users', () => {
  it("drops the previous user's cached data when another account takes over in another tab", async () => {
    const tokenA = fakeJwt('user-a');
    const tokenB = fakeJwt('user-b');
    server.use(
      http.post(`${API}/auth/refresh`, () => HttpResponse.json({ accessToken: tokenA })),
      http.get(`${API}/me`, ({ request }) =>
        HttpResponse.json(
          request.headers.get('Authorization') === `Bearer ${tokenB}`
            ? profile({ email: 'b@example.com', emailVerified: true })
            : profile({ email: 'a@example.com', emailVerified: false }),
        ),
      ),
    );
    renderAt('/');
    expect(await screen.findByText(tr.layout.emailBanner.text)).toBeInTheDocument();

    const otherTab = new BroadcastChannel('kovan-auth');
    otherTab.postMessage({ type: 'token', accessToken: tokenB });

    await waitFor(() =>
      expect(screen.queryByText(tr.layout.emailBanner.text)).not.toBeInTheDocument(),
    );
    otherTab.close();
  });
});

describe('unverified e-mail banner', () => {
  it('is not shown to a verified user', async () => {
    server.use(...signedInHandlers());
    renderAt('/');

    await heading(tr.pages.home.title);
    await act(() => delay(20));
    expect(screen.queryByText(tr.layout.emailBanner.text)).not.toBeInTheDocument();
  });

  it('sends a new link', async () => {
    server.use(
      ...signedInHandlers({ emailVerified: false }),
      http.post(`${API}/auth/resend-verification`, ({ request }) =>
        request.headers.get('Authorization') === 'Bearer restored-token'
          ? new HttpResponse(null, { status: 202 })
          : problem(401, 'AUTH_UNAUTHENTICATED'),
      ),
    );
    renderAt('/');

    expect(await screen.findByText(tr.layout.emailBanner.text)).toBeInTheDocument();
    await userEvent
      .setup()
      .click(screen.getByRole('button', { name: tr.layout.emailBanner.resend }));

    expect(await screen.findByText(tr.layout.emailBanner.sent)).toBeInTheDocument();
  });

  it('asks to wait when rate limited', async () => {
    server.use(
      ...signedInHandlers({ emailVerified: false }),
      http.post(`${API}/auth/resend-verification`, () =>
        problem(429, 'RATE_LIMITED', { headers: { 'Retry-After': '120' } }),
      ),
    );
    renderAt('/');

    await userEvent
      .setup()
      .click(await screen.findByRole('button', { name: tr.layout.emailBanner.resend }));

    expect(
      await screen.findByText(tr.layout.emailBanner.wait.replace('{{count}}', '2')),
    ).toBeInTheDocument();
  });

  it('disappears when the address turns out to be verified already', async () => {
    server.use(
      ...signedInHandlers({ emailVerified: false }),
      http.post(`${API}/auth/resend-verification`, () =>
        problem(409, 'AUTH_EMAIL_ALREADY_VERIFIED'),
      ),
    );
    renderAt('/');

    await userEvent
      .setup()
      .click(await screen.findByRole('button', { name: tr.layout.emailBanner.resend }));

    await act(() => delay(20));
    expect(screen.queryByText(tr.layout.emailBanner.text)).not.toBeInTheDocument();
  });
});
