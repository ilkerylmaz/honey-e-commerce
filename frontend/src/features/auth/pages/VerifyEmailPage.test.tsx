import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { API, problem } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { VerifyEmailPage } from './VerifyEmailPage';

function renderVerify(path: string) {
  const rendered = renderRoutes([{ path: '/eposta-dogrula', element: <VerifyEmailPage /> }], path);
  return Object.assign(userEvent.setup(), rendered);
}

describe('VerifyEmailPage', () => {
  it('sends the token with the password and shows the verified card', async () => {
    let body: unknown;
    server.use(
      http.post(`${API}/auth/verify-email`, async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const user = renderVerify('/eposta-dogrula?token=abc123');

    await user.type(screen.getByLabelText(tr.auth.fields.password), 'kovan-bal-2026');
    await user.click(screen.getByRole('button', { name: tr.auth.verifyEmail.submit }));

    expect(
      await screen.findByRole('heading', { level: 1, name: tr.auth.verifyEmail.doneTitle }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: tr.auth.verifyEmail.login })).toHaveAttribute(
      'href',
      '/giris',
    );
    expect(body).toEqual({ token: 'abc123', password: 'kovan-bal-2026' });
  });

  it('offers the password reset and a retry when the link or password is wrong', async () => {
    let attempts = 0;
    server.use(
      http.post(`${API}/auth/verify-email`, () => {
        attempts += 1;
        return attempts === 1
          ? problem(400, 'AUTH_TOKEN_INVALID')
          : new HttpResponse(null, { status: 204 });
      }),
    );
    const user = renderVerify('/eposta-dogrula?token=abc123');

    await user.type(screen.getByLabelText(tr.auth.fields.password), 'yanlis-sifre');
    await user.click(screen.getByRole('button', { name: tr.auth.verifyEmail.submit }));

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.auth.verifyEmail.failed);
    expect(screen.getByRole('link', { name: 'Şifreni sıfırla' })).toHaveAttribute(
      'href',
      '/sifremi-unuttum',
    );

    await user.click(screen.getByRole('button', { name: tr.common.retry }));

    expect(
      await screen.findByRole('heading', { level: 1, name: tr.auth.verifyEmail.doneTitle }),
    ).toBeInTheDocument();
  });

  it('explains a link without a token', () => {
    renderVerify('/eposta-dogrula');

    expect(screen.getByRole('alert')).toHaveTextContent(tr.auth.verifyEmail.missingToken);
    expect(screen.queryByLabelText(tr.auth.fields.password)).not.toBeInTheDocument();
  });

  it('removes the token from the address but still sends it', async () => {
    let body: unknown;
    server.use(
      http.post(`${API}/auth/verify-email`, async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const user = renderVerify('/eposta-dogrula?token=secret-token');

    await waitFor(() => expect(user.router.state.location.search).toBe(''));
    expect(user.router.state.location.pathname).toBe('/eposta-dogrula');

    await user.type(screen.getByLabelText(tr.auth.fields.password), 'kovan-bal-2026');
    await user.click(screen.getByRole('button', { name: tr.auth.verifyEmail.submit }));

    await screen.findByRole('heading', { level: 1, name: tr.auth.verifyEmail.doneTitle });
    expect(body).toEqual({ token: 'secret-token', password: 'kovan-bal-2026' });
    await waitFor(() => expect(user.queryClient.getMutationCache().getAll()).toHaveLength(0));
  });
});
