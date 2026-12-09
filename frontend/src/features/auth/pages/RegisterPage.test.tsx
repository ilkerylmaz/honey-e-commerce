import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { RegisterPage } from './RegisterPage';

const strip = (text: string) => text.replace(/<\/?a>/g, '');

let lastQueryClient: ReturnType<typeof renderRoutes>['queryClient'] | undefined;

function renderRegister() {
  lastQueryClient = renderRoutes(
    [{ path: '/kayit', element: <RegisterPage /> }],
    '/kayit',
  ).queryClient;
  return userEvent.setup();
}

async function fill(user: ReturnType<typeof userEvent.setup>, password = 'kovan-bal-2026') {
  await user.type(screen.getByLabelText(tr.auth.fields.firstName), 'Deniz');
  await user.type(screen.getByLabelText(tr.auth.fields.lastName), 'Kaya');
  await user.type(screen.getByLabelText(tr.auth.fields.email), 'deniz@example.com');
  await user.type(screen.getByLabelText(tr.auth.fields.password), password);
}

const consent = (text: string) => screen.getByRole('checkbox', { name: new RegExp(strip(text)) });

describe('RegisterPage', () => {
  it('requires a 10 character password and both mandatory consents', async () => {
    const user = renderRegister();
    await fill(user, 'kisa');

    await user.click(screen.getByRole('button', { name: tr.auth.register.submit }));

    expect(await screen.findByText(tr.validation.PASSWORD_TOO_SHORT)).toBeInTheDocument();
    expect(screen.getAllByText(tr.validation.AssertTrue)).toHaveLength(2);
    expect(consent(tr.auth.register.acceptPrivacyNotice)).toHaveAttribute('aria-invalid', 'true');
  });

  it('rejects names with digits', async () => {
    const user = renderRegister();

    await user.type(screen.getByLabelText(tr.auth.fields.firstName), 'Deniz2');
    await user.click(screen.getByRole('button', { name: tr.auth.register.submit }));

    expect(await screen.findByText(tr.validation.NAME_INVALID_CHARACTERS)).toBeInTheDocument();
  });

  it('links the consents to their documents', () => {
    renderRegister();

    expect(
      screen.getByRole('link', { name: /Mesafeli satış ve üyelik sözleşmesini/ }),
    ).toHaveAttribute('href', '/mesafeli-satis');
    expect(screen.getByRole('link', { name: /KVKK aydınlatma metnini/ })).toHaveAttribute(
      'href',
      '/kvkk',
    );
  });

  it('shows the backend field error on the field', async () => {
    server.use(
      http.post(`${API}/auth/register`, () =>
        HttpResponse.json(
          {
            status: 400,
            code: 'VALIDATION_FAILED',
            errors: [{ field: 'password', code: 'PASSWORD_TOO_COMMON' }],
          },
          { status: 400 },
        ),
      ),
    );
    const user = renderRegister();
    await fill(user);
    await user.click(consent(tr.auth.register.acceptMembershipAgreement));
    await user.click(consent(tr.auth.register.acceptPrivacyNotice));

    await user.click(screen.getByRole('button', { name: tr.auth.register.submit }));

    expect(await screen.findByText(tr.validation.PASSWORD_TOO_COMMON)).toBeInTheDocument();
  });

  it('sends the form and shows the check-your-inbox state without signing in', async () => {
    let body: unknown;
    server.use(
      http.post(`${API}/auth/register`, async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 202 });
      }),
    );
    const user = renderRegister();
    await fill(user);
    await user.click(consent(tr.auth.register.acceptMembershipAgreement));
    await user.click(consent(tr.auth.register.acceptPrivacyNotice));

    await user.click(screen.getByRole('button', { name: tr.auth.register.submit }));

    expect(
      await screen.findByRole('heading', { level: 1, name: tr.auth.checkEmail.title }),
    ).toHaveFocus();
    expect(
      screen.getByText(tr.auth.checkEmail.text.replace('{{email}}', 'deniz@example.com')),
    ).toBeInTheDocument();
    expect(body).toEqual({
      firstName: 'Deniz',
      lastName: 'Kaya',
      email: 'deniz@example.com',
      password: 'kovan-bal-2026',
      acceptMembershipAgreement: true,
      acceptPrivacyNotice: true,
      commercialMessageConsent: false,
    });
    expect(useAuthStore.getState().accessToken).toBeNull();
    await waitFor(() => expect(lastQueryClient?.getMutationCache().getAll()).toHaveLength(0));

    // A quiet text button, not the primary action; for now it sends nothing (no handler is set
    // up, and an unexpected request would fail the test).
    const resend = screen.getByRole('button', { name: tr.auth.checkEmail.resend });
    await user.click(resend);
    expect(resend).not.toHaveClass('bg-primary');
  });
});
