import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import { renderAccount } from '../test-utils';

const label = (text: string) => screen.getByLabelText(text);

async function openSecurity() {
  const rendered = renderAccount('/hesabim/guvenlik');
  await screen.findByRole('heading', { level: 2, name: tr.account.security.title });
  return rendered;
}

async function changePassword(current: string, next: string, confirm = next) {
  const user = userEvent.setup();
  await user.type(label(tr.account.security.currentPassword), current);
  await user.type(label(tr.account.security.newPassword), next);
  await user.type(label(tr.account.security.confirmPassword), confirm);
  await user.click(screen.getByRole('button', { name: tr.account.security.submit }));
}

describe('SecurityPage: change password', () => {
  it('checks that the new passwords match before sending anything', async () => {
    let called = false;
    server.use(
      http.post(`${API}/me/change-password`, () => {
        called = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    await openSecurity();

    await changePassword('eski-sifre-123', 'yeni-sifre-456', 'yeni-sifre-789');

    expect(await screen.findByText(tr.validation.PASSWORDS_DO_NOT_MATCH)).toBeInTheDocument();
    expect(called).toBe(false);
  });

  it('marks the current password when it is wrong, leaving no password in the cache', async () => {
    server.use(
      http.post(`${API}/me/change-password`, () => problem(400, 'AUTH_CURRENT_PASSWORD_INCORRECT')),
    );
    const { queryClient } = await openSecurity();

    await changePassword('yanlis-sifre-1', 'yeni-sifre-456');

    expect(await screen.findByText(tr.validation.AUTH_CURRENT_PASSWORD_INCORRECT)).toBeVisible();
    expect(label(tr.account.security.currentPassword)).toHaveAttribute('aria-invalid', 'true');
    expect(label(tr.account.security.currentPassword)).toHaveFocus();
    expect(queryClient.getMutationCache().getAll()).toHaveLength(0);
  });

  it('changes the password, keeps this session and clears the form', async () => {
    let body: unknown;
    server.use(
      http.post(`${API}/me/change-password`, async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { queryClient } = await openSecurity();

    await changePassword('eski-sifre-123', 'yeni-sifre-456');

    expect(await screen.findByRole('status')).toHaveTextContent(tr.account.security.changed);
    expect(body).toEqual({ currentPassword: 'eski-sifre-123', newPassword: 'yeni-sifre-456' });
    expect(label(tr.account.security.currentPassword)).toHaveValue('');
    expect(label(tr.account.security.newPassword)).toHaveValue('');
    expect(useAuthStore.getState().status).toBe('authenticated');
    expect(queryClient.getMutationCache().getAll()).toHaveLength(0);
  });

  it('shows a policy error from the backend on the new password', async () => {
    server.use(
      http.post(`${API}/me/change-password`, () =>
        HttpResponse.json(
          {
            status: 400,
            code: 'VALIDATION_FAILED',
            errors: [{ field: 'newPassword', code: 'PASSWORD_TOO_COMMON' }],
          },
          { status: 400 },
        ),
      ),
    );
    await openSecurity();

    await changePassword('eski-sifre-123', 'deniz@example.com');

    expect(await screen.findByText(tr.validation.PASSWORD_TOO_COMMON)).toBeInTheDocument();
  });

  it('says how long to wait when rate limited', async () => {
    server.use(
      http.post(`${API}/me/change-password`, () =>
        problem(429, 'RATE_LIMITED', { headers: { 'Retry-After': '180' } }),
      ),
    );
    await openSecurity();

    await changePassword('eski-sifre-123', 'yeni-sifre-456');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      tr.account.retryIn.replace('{{count}}', '3'),
    );
  });
});

describe('SecurityPage: sign out everywhere', () => {
  it('ends every session and goes to the login page', async () => {
    let called = false;
    server.use(
      http.post(`${API}/auth/logout-all`, () => {
        called = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { router } = await openSecurity();

    await userEvent
      .setup()
      .click(screen.getByRole('button', { name: tr.account.security.logoutAll.submit }));

    expect(await screen.findByRole('heading', { name: 'login page' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/giris');
    expect(router.state.location.search).toBe('');
    expect(router.state.location.state).toEqual({ notice: 'signedOutEverywhere' });
    expect(called).toBe(true);
    expect(useAuthStore.getState()).toMatchObject({ status: 'anonymous', accessToken: null });
  });

  it('stays signed in and says so when the server did not answer', async () => {
    server.use(http.post(`${API}/auth/logout-all`, () => HttpResponse.error()));
    await openSecurity();

    await userEvent
      .setup()
      .click(screen.getByRole('button', { name: tr.account.security.logoutAll.submit }));

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.UNKNOWN);
    expect(useAuthStore.getState().status).toBe('authenticated');
  });
});

describe('SecurityPage: delete account', () => {
  async function confirmDeletion(password: string) {
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: tr.account.security.deletion.start }));
    const confirm = screen.getByRole('form', { name: tr.account.security.deletion.confirmTitle });
    expect(within(confirm).getByLabelText(tr.account.security.deletion.password)).toHaveFocus();
    await user.type(
      within(confirm).getByLabelText(tr.account.security.deletion.password),
      password,
    );
    await user.click(
      within(confirm).getByRole('button', { name: tr.account.security.deletion.confirm }),
    );
  }

  it('asks again when the password is wrong', async () => {
    let logoutCalled = false;
    server.use(
      http.post(`${API}/me/deletion`, () => problem(400, 'AUTH_CURRENT_PASSWORD_INCORRECT')),
      http.post(`${API}/auth/logout`, () => {
        logoutCalled = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { queryClient } = await openSecurity();

    await confirmDeletion('yanlis-sifre');

    expect(await screen.findByText(tr.validation.AUTH_CURRENT_PASSWORD_INCORRECT)).toBeVisible();
    expect(label(tr.account.security.deletion.password)).toHaveAttribute('aria-invalid', 'true');
    expect(useAuthStore.getState().status).toBe('authenticated');
    expect(logoutCalled).toBe(false);
    expect(queryClient.getMutationCache().getAll()).toHaveLength(0);
  });

  it('refuses to delete the last admin', async () => {
    server.use(http.post(`${API}/me/deletion`, () => problem(409, 'ACCOUNT_LAST_ADMIN')));
    await openSecurity();

    await confirmDeletion('dogru-sifre-123');

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.ACCOUNT_LAST_ADMIN);
    expect(useAuthStore.getState().status).toBe('authenticated');
  });

  it('can be cancelled', async () => {
    await openSecurity();
    const user = userEvent.setup();

    await user.click(screen.getByRole('button', { name: tr.account.security.deletion.start }));
    await user.click(screen.getByRole('button', { name: tr.account.security.deletion.cancel }));

    expect(screen.queryByLabelText(tr.account.security.deletion.password)).not.toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: tr.account.security.deletion.start }),
    ).toBeInTheDocument();
  });

  it('deletes the account, signs out and goes home with a notice', async () => {
    let body: unknown;
    let logoutCalled = false;
    server.use(
      http.post(`${API}/me/deletion`, async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 204 });
      }),
      http.post(`${API}/auth/logout`, () => {
        logoutCalled = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { router, queryClient } = await openSecurity();

    await confirmDeletion('dogru-sifre-123');

    expect(await screen.findByRole('heading', { name: 'other page' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
    expect(router.state.location.state).toEqual({ notice: 'accountDeleted' });
    expect(body).toEqual({ password: 'dogru-sifre-123' });
    await waitFor(() => expect(useAuthStore.getState().status).toBe('anonymous'));
    expect(logoutCalled).toBe(true);
    expect(queryClient.getMutationCache().getAll()).toHaveLength(0);
  });
});
