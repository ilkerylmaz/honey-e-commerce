import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { UpdateProfileRequest } from '@/shared/api/generated/model';
import { API, problem, profile } from '@/test/auth';
import { server } from '@/test/server';
import { renderAccount } from '../test-utils';

const fields = {
  firstName: () => screen.getByLabelText(tr.auth.fields.firstName),
  lastName: () => screen.getByLabelText(tr.auth.fields.lastName),
  email: () => screen.getByLabelText(tr.account.profile.email),
  phone: () => screen.getByLabelText(tr.account.profile.phone),
  consent: () =>
    screen.getByRole('checkbox', { name: tr.account.profile.commercialMessageConsent }),
};

/** GET /me answers with the stored profile; PATCH /me records its body and echoes it back. */
function profileApi(stored = profile({ phone: '+905321234567' })) {
  const sent: UpdateProfileRequest[] = [];
  let current = stored;
  server.use(
    http.get(`${API}/me`, () => HttpResponse.json(current)),
    http.patch(`${API}/me`, async ({ request }) => {
      const body = (await request.json()) as UpdateProfileRequest;
      sent.push(body);
      current = { ...current, ...body, phone: body.phone === '' ? undefined : body.phone };
      return HttpResponse.json(current);
    }),
  );
  return sent;
}

const save = () =>
  userEvent.setup().click(screen.getByRole('button', { name: tr.account.profile.submit }));

describe('ProfilePage', () => {
  it('shows the profile, the stored phone in the 05XX form and a read-only e-mail', async () => {
    profileApi();
    renderAccount('/hesabim');

    expect(
      await screen.findByRole('heading', { level: 2, name: tr.account.profile.title }),
    ).toBeInTheDocument();
    expect(await screen.findByDisplayValue('Deniz')).toBe(fields.firstName());
    expect(fields.lastName()).toHaveValue('Kaya');
    expect(fields.phone()).toHaveValue('0532 123 45 67');
    expect(fields.email()).toHaveValue('deniz@example.com');
    expect(fields.email()).toHaveAttribute('readonly');
    expect(fields.email()).toHaveAccessibleDescription(tr.account.profile.emailHint);
    expect(fields.consent()).not.toBeChecked();
  });

  it('sends every field with the phone as +90 and confirms', async () => {
    const sent = profileApi();
    renderAccount('/hesabim');
    const user = userEvent.setup();
    await screen.findByDisplayValue('Deniz');

    await user.clear(fields.firstName());
    await user.type(fields.firstName(), '  Ayşe ');
    await user.clear(fields.phone());
    await user.type(fields.phone(), '0505 111 22 33');
    await user.click(fields.consent());
    await save();

    expect(await screen.findByRole('status')).toHaveTextContent(tr.account.profile.saved);
    expect(sent).toEqual([
      {
        firstName: 'Ayşe',
        lastName: 'Kaya',
        phone: '+905051112233',
        commercialMessageConsent: true,
      },
    ]);
    expect(fields.firstName()).toHaveValue('Ayşe');
    expect(fields.phone()).toHaveValue('0505 111 22 33');
  });

  it('clears the phone by sending an empty string', async () => {
    const sent = profileApi();
    renderAccount('/hesabim');
    await screen.findByDisplayValue('0532 123 45 67');

    await userEvent.setup().clear(fields.phone());
    await save();

    expect(await screen.findByRole('status')).toHaveTextContent(tr.account.profile.saved);
    expect(sent[0]?.phone).toBe('');
    expect(fields.phone()).toHaveValue('');
  });

  it('checks the fields before sending anything', async () => {
    const sent = profileApi();
    renderAccount('/hesabim');
    const user = userEvent.setup();
    await screen.findByDisplayValue('Deniz');

    await user.clear(fields.lastName());
    await user.clear(fields.phone());
    await user.type(fields.phone(), '12345');
    await save();

    expect(await screen.findByText(tr.validation.Phone)).toBeInTheDocument();
    expect(screen.getByText(tr.validation.NotBlank)).toBeInTheDocument();
    expect(fields.phone()).toHaveAttribute('aria-invalid', 'true');
    expect(sent).toEqual([]);
  });

  it("puts the backend's field errors on the fields", async () => {
    server.use(
      http.get(`${API}/me`, () => HttpResponse.json(profile())),
      http.patch(`${API}/me`, () =>
        HttpResponse.json(
          {
            status: 400,
            code: 'VALIDATION_FAILED',
            errors: [{ field: 'firstName', code: 'NAME_INVALID_CHARACTERS' }],
          },
          { status: 400 },
        ),
      ),
    );
    renderAccount('/hesabim');
    await screen.findByDisplayValue('Deniz');

    await save();

    expect(await screen.findByText(tr.validation.NAME_INVALID_CHARACTERS)).toBeInTheDocument();
    expect(fields.firstName()).toHaveAttribute('aria-invalid', 'true');
  });

  it('says how long to wait when rate limited', async () => {
    server.use(
      http.get(`${API}/me`, () => HttpResponse.json(profile())),
      http.patch(`${API}/me`, () =>
        problem(429, 'RATE_LIMITED', { headers: { 'Retry-After': '150' } }),
      ),
    );
    renderAccount('/hesabim');
    await screen.findByDisplayValue('Deniz');

    await save();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      tr.account.retryIn.replace('{{count}}', '3'),
    );
  });
});
