import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { API, problem } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { ForgotPasswordPage } from './ForgotPasswordPage';
import { ResetPasswordPage } from './ResetPasswordPage';

describe('ForgotPasswordPage', () => {
  it('always ends on the check-your-inbox screen', async () => {
    let body: unknown;
    server.use(
      http.post(`${API}/auth/forgot-password`, async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 202 });
      }),
    );
    renderRoutes(
      [{ path: '/sifremi-unuttum', element: <ForgotPasswordPage /> }],
      '/sifremi-unuttum',
    );
    const user = userEvent.setup();

    await user.type(screen.getByLabelText(tr.auth.fields.email), '  Deniz@example.com ');
    await user.click(screen.getByRole('button', { name: tr.auth.forgotPassword.submit }));

    expect(
      await screen.findByRole('heading', { level: 1, name: tr.auth.forgotPassword.sentTitle }),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: tr.auth.forgotPassword.resend })).toBeInTheDocument();
    expect(body).toEqual({ email: 'Deniz@example.com' });
  });
});

describe('ResetPasswordPage', () => {
  function renderReset(path: string) {
    const { router, queryClient } = renderRoutes(
      [
        { path: '/sifre-sifirla', element: <ResetPasswordPage /> },
        { path: '/giris', element: <p>login</p> },
      ],
      path,
    );
    return { router, queryClient, user: userEvent.setup() };
  }

  async function fill(user: ReturnType<typeof userEvent.setup>, confirm = 'yeni-sifre-2026') {
    await user.type(screen.getByLabelText(tr.auth.resetPassword.newPassword), 'yeni-sifre-2026');
    await user.type(screen.getByLabelText(tr.auth.resetPassword.confirmPassword), confirm);
    await user.click(screen.getByRole('button', { name: tr.auth.resetPassword.submit }));
  }

  it('requires the two passwords to match', async () => {
    const { user } = renderReset('/sifre-sifirla?token=t1');

    await fill(user, 'baska-sifre-2026');

    expect(await screen.findByText(tr.validation.PASSWORDS_DO_NOT_MATCH)).toBeInTheDocument();
  });

  it('sets the password and returns to login with a notice', async () => {
    let body: unknown;
    server.use(
      http.post(`${API}/auth/reset-password`, async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { router, user } = renderReset('/sifre-sifirla?token=t1');

    await fill(user);

    expect(await screen.findByText('login')).toBeInTheDocument();
    expect(router.state.location.search).toBe('?reset=1');
    expect(body).toEqual({ token: 't1', newPassword: 'yeni-sifre-2026' });
  });

  it('offers a new link when the token is no longer valid', async () => {
    server.use(http.post(`${API}/auth/reset-password`, () => problem(400, 'AUTH_TOKEN_INVALID')));
    const { user, router, queryClient } = renderReset('/sifre-sifirla?token=t1');
    await waitFor(() => expect(router.state.location.search).toBe(''));

    await fill(user);

    await waitFor(() => expect(queryClient.getMutationCache().getAll()).toHaveLength(0));
    expect(await screen.findByRole('alert')).toHaveTextContent(tr.auth.resetPassword.invalidLink);
    expect(screen.getByRole('link', { name: tr.auth.resetPassword.requestNew })).toHaveAttribute(
      'href',
      '/sifremi-unuttum',
    );
  });
});
