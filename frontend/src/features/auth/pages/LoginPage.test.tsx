import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { useAuthStore } from '@/shared/auth/auth-store';
import { useToastStore } from '@/shared/ui/toast-store';
import { API, problem } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { LoginPage } from './LoginPage';

function renderLogin(path = '/giris') {
  return renderRoutes(
    [
      { path: '/giris', element: <LoginPage /> },
      { path: '*', element: <p>elsewhere</p> },
    ],
    path,
  );
}

async function fillAndSubmit(email = 'deniz@example.com', password = 'dogru-sifre-123') {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText(tr.auth.fields.email), email);
  await user.type(screen.getByLabelText(tr.auth.fields.password), password);
  await user.click(screen.getByRole('button', { name: tr.auth.login.submit }));
}

describe('LoginPage', () => {
  it('validates the fields before sending anything', async () => {
    renderLogin();
    const user = userEvent.setup();

    await user.type(screen.getByLabelText(tr.auth.fields.email), 'not-an-email');
    await user.click(screen.getByRole('button', { name: tr.auth.login.submit }));

    expect(await screen.findByText(tr.validation.Email)).toBeInTheDocument();
    expect(screen.getByText(tr.validation.NotBlank)).toBeInTheDocument();
    expect(screen.getByLabelText(tr.auth.fields.email)).toHaveAttribute('aria-invalid', 'true');
  });

  it('stores the token and goes to the next page', async () => {
    let body: unknown;
    server.use(
      http.post(`${API}/auth/login`, async ({ request }) => {
        body = await request.json();
        return HttpResponse.json({ accessToken: 'new-token', expiresIn: 900 });
      }),
    );
    const { router } = renderLogin('/giris?next=%2Fhesabim%2Fadresler');

    await fillAndSubmit();

    expect(await screen.findByText('elsewhere')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/hesabim/adresler');
    expect(body).toEqual({ email: 'deniz@example.com', password: 'dogru-sifre-123' });
    expect(useAuthStore.getState()).toMatchObject({
      accessToken: 'new-token',
      status: 'authenticated',
    });
  });

  it('ignores a next parameter that leaves the site', async () => {
    server.use(http.post(`${API}/auth/login`, () => HttpResponse.json({ accessToken: 't' })));
    const { router } = renderLogin('/giris?next=%2F%2Fevil.com');

    await fillAndSubmit();

    await screen.findByText('elsewhere');
    expect(router.state.location.pathname).toBe('/');
  });

  describe('with a favorite', () => {
    const ID = '10000000-0000-4000-8000-000000000001';
    const added: unknown[] = [];
    const api = (answer: () => Response) => {
      added.length = 0;
      server.use(
        http.post(`${API}/auth/login`, () => HttpResponse.json({ accessToken: 't' })),
        http.put(`${API}/me/favorites/:id`, ({ params, request }) => {
          added.push([params.id, request.headers.get('Authorization')]);
          return answer();
        }),
      );
    };

    // Spec F3 §10, criterion 18.
    it('adds the product before going back', async () => {
      api(() => new HttpResponse(null, { status: 204 }));
      const { router } = renderLogin(`/giris?next=%2Fkategori%2Fbal&favorite=${ID}`);

      await fillAndSubmit();

      await screen.findByText('elsewhere');
      expect(added).toEqual([[ID, 'Bearer t']]);
      expect(router.state.location.pathname).toBe('/kategori/bal');
      expect(router.state.location.search).toBe('');
    });

    it('goes back and tells in a toast when the product cannot be added', async () => {
      api(() => problem(409, 'FAVORITE_LIMIT_REACHED'));
      const { router } = renderLogin(`/giris?next=%2Fkategori%2Fbal&favorite=${ID}`);

      await fillAndSubmit();

      await screen.findByText('elsewhere');
      expect(router.state.location.pathname).toBe('/kategori/bal');
      expect(useToastStore.getState().toasts).toMatchObject([
        { tone: 'error', lines: [tr.errors.FAVORITE_LIMIT_REACHED] },
      ]);
    });

    it('ignores a value that is no product id', async () => {
      api(() => new HttpResponse(null, { status: 204 }));
      renderLogin('/giris?favorite=..%2F..%2Fcart');

      await fillAndSubmit();

      await screen.findByText('elsewhere');
      expect(added).toEqual([]);
    });
  });

  it('shows wrong credentials from the error code', async () => {
    server.use(http.post(`${API}/auth/login`, () => problem(401, 'AUTH_INVALID_CREDENTIALS')));
    renderLogin();

    await fillAndSubmit();

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.AUTH_INVALID_CREDENTIALS);
    expect(useAuthStore.getState().accessToken).toBeNull();
  });

  it('tells a locked account how many minutes to wait', async () => {
    server.use(
      http.post(`${API}/auth/login`, () =>
        problem(429, 'AUTH_TOO_MANY_ATTEMPTS', { headers: { 'Retry-After': '780' } }),
      ),
    );
    renderLogin();

    await fillAndSubmit();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      tr.auth.login.lockedFor.replace('{{count}}', '13'),
    );
  });

  it('puts backend field errors on the fields', async () => {
    server.use(
      http.post(`${API}/auth/login`, () =>
        HttpResponse.json(
          { status: 400, code: 'VALIDATION_FAILED', errors: [{ field: 'email', code: 'Email' }] },
          { status: 400 },
        ),
      ),
    );
    renderLogin();

    await fillAndSubmit();

    expect(await screen.findByText(tr.validation.Email)).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('confirms a password reset', () => {
    renderLogin('/giris?reset=1');

    expect(screen.getByRole('status')).toHaveTextContent(tr.auth.login.passwordResetDone);
  });

  it('shows and hides the password', async () => {
    renderLogin();
    const user = userEvent.setup();
    const toggle = screen.getByRole('button', { name: tr.auth.fields.showPassword });

    expect(screen.getByLabelText(tr.auth.fields.password)).toHaveAttribute('type', 'password');
    await user.click(toggle);
    expect(toggle).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByLabelText(tr.auth.fields.password)).toHaveAttribute('type', 'text');
  });

  it('keeps neither the password nor the token in the mutation cache', async () => {
    server.use(
      http.post(`${API}/auth/login`, () => HttpResponse.json({ accessToken: 'secret-token' })),
    );
    const { queryClient } = renderLogin();

    await fillAndSubmit();
    await screen.findByText('elsewhere');

    await waitFor(() => expect(queryClient.getMutationCache().getAll()).toHaveLength(0));
  });

  it('drops a failed attempt from the mutation cache too', async () => {
    server.use(http.post(`${API}/auth/login`, () => problem(401, 'AUTH_INVALID_CREDENTIALS')));
    const { queryClient } = renderLogin();

    await fillAndSubmit();
    await screen.findByRole('alert');

    await waitFor(() => expect(queryClient.getMutationCache().getAll()).toHaveLength(0));
  });

  it('lets the next start-up restore the session again', async () => {
    sessionStorage.setItem('kovan-skip-restore', '1');
    server.use(http.post(`${API}/auth/login`, () => HttpResponse.json({ accessToken: 't' })));
    renderLogin();

    await fillAndSubmit();
    await screen.findByText('elsewhere');

    expect(sessionStorage.getItem('kovan-skip-restore')).toBeNull();
  });
});
