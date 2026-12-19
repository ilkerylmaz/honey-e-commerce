import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type { ShippingResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, problem, signedInHandlers } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { adminSettingsRoutes } from '../routes';

const SETTINGS_API = `${API}/admin/settings/shipping`;
const text = trAdmin.adminSettings.shipping;

/** Stores what is sent, as the backend does, and keeps the requests. */
function settingsApi(initial: ShippingResponse = { flatFee: '49.00', freeThreshold: '750.00' }) {
  const state = { stored: initial, sent: [] as unknown[] };
  server.use(
    http.get(SETTINGS_API, () => HttpResponse.json(state.stored)),
    http.put(SETTINGS_API, async ({ request }) => {
      const body = (await request.json()) as ShippingResponse;
      state.sent.push(body);
      state.stored = body;
      return HttpResponse.json(body);
    }),
  );
  return state;
}

function renderSettings(permissions: string[] = []) {
  server.use(
    ...signedInHandlers({
      roles: ['ADMIN'],
      permissions: ['dashboard:read', 'settings:write', ...permissions],
    }),
  );
  useAuthStore.setState({ accessToken: 'access-token', status: 'authenticated' });
  return renderRoutes([{ path: '/admin', children: adminSettingsRoutes }], '/admin/ayarlar');
}

const flatFee = () => screen.findByRole('textbox', { name: text.flatFee });
const freeThreshold = () => screen.findByRole('textbox', { name: text.freeThreshold });
const save = () => screen.getByRole('button', { name: text.submit });

async function type(field: HTMLElement, value: string) {
  const user = userEvent.setup();
  await user.clear(field);
  if (value) {
    await user.type(field, value);
  }
}

/** Spec F5 §5.7, acceptance criterion 27. */
describe('SettingsPage', () => {
  beforeAll(() => import('./SettingsPage'), 30_000);

  it('shows the stored amounts and saves new ones', async () => {
    const api = settingsApi();
    const { queryClient } = renderSettings();
    // As after a look at the storefront.
    queryClient.setQueryData(['/api/v1/shipping'], api.stored);
    queryClient.setQueryData(['/api/v1/cart'], {});

    expect(await flatFee()).toHaveValue('49,00');
    expect(await freeThreshold()).toHaveValue('750,00');
    await type(await flatFee(), '59,9');
    await type(await freeThreshold(), '1000');
    await userEvent.click(save());

    expect(await screen.findByText(text.saved)).toBeInTheDocument();
    expect(api.sent).toEqual([{ flatFee: '59.90', freeThreshold: '1000.00' }]);
    expect(await flatFee()).toHaveValue('59,90');
    expect(await freeThreshold()).toHaveValue('1000,00');
    expect(queryClient.getQueryState(['/api/v1/shipping'])?.isInvalidated).toBe(true);
    expect(queryClient.getQueryState(['/api/v1/cart'])?.isInvalidated).toBe(true);
  });

  it('accepts 0 for free shipping', async () => {
    const api = settingsApi();
    renderSettings();

    await type(await freeThreshold(), '0');
    await userEvent.click(save());

    expect(await screen.findByText(text.saved)).toBeInTheDocument();
    expect(api.sent).toEqual([{ flatFee: '49.00', freeThreshold: '0.00' }]);
  });

  it.each([
    ['', tr.validation.NotNull],
    ['-1', tr.validation.SHIPPING_AMOUNT_INVALID],
    ['49,999', tr.validation.SHIPPING_AMOUNT_INVALID],
    ['1.500', tr.validation.SHIPPING_AMOUNT_INVALID],
    ['100000', tr.validation.SHIPPING_AMOUNT_INVALID],
    ['kırk', tr.validation.SHIPPING_AMOUNT_INVALID],
  ])('does not send "%s"', async (value, message) => {
    const api = settingsApi();
    renderSettings();

    await type(await flatFee(), value);
    await userEvent.click(save());

    expect(await screen.findByText(message)).toBeInTheDocument();
    expect(await flatFee()).toBeInvalid();
    expect(api.sent).toEqual([]);
  });

  it('says why saving failed and keeps what was typed', async () => {
    settingsApi();
    server.use(http.put(SETTINGS_API, () => problem(403, 'AUTH_ACCOUNT_DISABLED')));
    renderSettings();

    await type(await flatFee(), '60');
    await userEvent.click(save());

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.AUTH_ACCOUNT_DISABLED);
    expect(await flatFee()).toHaveValue('60');
  });

  it('follows another admin, but not in a field that is being changed', async () => {
    const api = settingsApi();
    const { queryClient } = renderSettings();
    await type(await flatFee(), '55');

    api.stored = { flatFee: '70.00', freeThreshold: '900.00' };
    await queryClient.invalidateQueries({ queryKey: ['/api/v1/admin/settings/shipping'] });

    await waitFor(async () => expect(await freeThreshold()).toHaveValue('900,00'));
    expect(await flatFee()).toHaveValue('55');
  });

  it('offers to load the settings again', async () => {
    server.use(http.get(SETTINGS_API, () => problem(400, 'VALIDATION_FAILED')));
    renderSettings();
    expect(await screen.findByText(text.loadFailed)).toBeInTheDocument();

    settingsApi();
    await userEvent.click(screen.getByRole('button', { name: tr.common.retry }));

    expect(await flatFee()).toHaveValue('49,00');
  });

  it('links to the history for an admin with audit:read', async () => {
    settingsApi();
    renderSettings(['audit:read']);

    expect(await screen.findByRole('link', { name: trAdmin.admin.history })).toHaveAttribute(
      'href',
      '/admin/islem-kayitlari?type=SHIPPING_SETTINGS',
    );
  });
});
