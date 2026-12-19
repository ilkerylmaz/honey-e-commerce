import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type { AdminOrderSummaryResponse, AdminUserResponse } from '@/shared/api/generated/model';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import { account, PAGE, renderAdminUsers, USER_ID, userApi, USERS_API } from '../test-utils';

const text = trAdmin.adminUsers;
const ONE = `${USERS_API}/${USER_ID}`;
const ban = {
  bannedAt: '2026-12-17T09:00:00Z',
  reason: 'Sahte sipariş',
  bannedBy: 'ada@kovan.com',
};
const lastOrder: AdminOrderSummaryResponse = {
  number: 'KV-2026-000007',
  placedAt: '2026-12-16T11:32:00Z',
  status: 'PAID',
  recipientName: 'Deniz Kaya',
  itemCount: 3,
  grandTotal: '767.00',
  refundOpen: false,
};

const loaded = () => screen.findByRole('heading', { level: 1, name: 'Deniz Kaya' });
const button = (name: string) => screen.getByRole('button', { name });
const actionButtons = () => {
  const group = screen.queryByRole('group', { name: text.detail.actions });
  return group
    ? within(group)
        .getAllByRole('button')
        .map((item) => item.textContent)
    : [];
};

describe('UserPage', () => {
  let ordersAsked: string[];

  function ordersApi(content: AdminOrderSummaryResponse[]) {
    server.use(
      http.get(`${API}/admin/orders`, ({ request }) => {
        ordersAsked.push(new URL(request.url).search);
        return HttpResponse.json({
          content,
          page: { number: 0, size: 5, totalElements: content.length, totalPages: 1 },
        });
      }),
    );
  }

  async function open(initial: AdminUserResponse, as?: Parameters<typeof renderAdminUsers>[1]) {
    const state = userApi(initial);
    const user = userEvent.setup();
    renderAdminUsers(PAGE, as);
    await loaded();
    return { state, user };
  }

  beforeAll(() => import('./UserPage'), 30_000);
  beforeEach(() => {
    ordersAsked = [];
    ordersApi([]);
  });

  it('shows the account and its last orders', async () => {
    ordersApi([lastOrder]);
    await open(account());

    expect(screen.getByText('deniz@example.com')).toBeInTheDocument();
    expect(screen.getByText('0532 123 45 67')).toBeInTheDocument();
    expect(screen.getByText(text.status.ACTIVE)).toBeInTheDocument();
    expect(screen.getByText(text.detail.yes)).toBeInTheDocument();
    expect(screen.queryByText(text.detail.ban)).not.toBeInTheDocument();
    expect(screen.queryByText(text.detail.lockedUntil)).not.toBeInTheDocument();
    expect(await screen.findByRole('link', { name: '#KV-2026-000007' })).toHaveAttribute(
      'href',
      '/admin/siparisler/KV-2026-000007',
    );
    expect(
      screen.getByRole('link', { name: text.orders.all.replace('{{count}}', '1') }),
    ).toHaveAttribute('href', `/admin/siparisler?user=${USER_ID}`);
    expect(ordersAsked).toEqual([`?userId=${USER_ID}&page=0&size=5`]);
  });

  it('does not ask for orders without order:manage', async () => {
    await open(account(), { permissions: [] });

    await waitFor(() => expect(actionButtons()).not.toEqual([]));
    expect(screen.queryByRole('heading', { name: text.orders.title })).not.toBeInTheDocument();
    expect(ordersAsked).toEqual([]);
    expect(screen.queryByRole('link', { name: trAdmin.admin.history })).not.toBeInTheDocument();
  });

  it('links to what admins did with the account, only with audit:read', async () => {
    await open(account(), { permissions: ['audit:read'] });

    expect(await screen.findByRole('link', { name: trAdmin.admin.history })).toHaveAttribute(
      'href',
      `/admin/islem-kayitlari?type=USER&entity=${USER_ID}`,
    );
  });

  it('shows why, when and by whom an account was banned', async () => {
    await open(account({ status: 'BANNED', ban }));

    const panel = screen.getByRole('region', { name: text.detail.ban });
    expect(panel).toHaveTextContent('Sahte sipariş');
    expect(panel).toHaveTextContent('17 Aralık 2026');
    expect(panel).toHaveTextContent('ada@kovan.com');
  });

  it.each<[string, Partial<AdminUserResponse>, string[]]>([
    ['active', {}, [text.grantAdmin.button, text.ban.button]],
    ['unverified', { status: 'PENDING_VERIFICATION' }, [text.ban.button]],
    ['banned', { status: 'BANNED', ban }, [text.unban.button]],
    ['admin', { roles: ['ADMIN', 'CUSTOMER'] }, [text.revokeAdmin.button, text.ban.button]],
    [
      'banned admin',
      { status: 'BANNED', roles: ['ADMIN'], ban },
      [text.revokeAdmin.button, text.unban.button],
    ],
  ])('offers only what can be done with an account that is %s', async (_, overrides, expected) => {
    await open(account(overrides));

    await waitFor(() => expect(actionButtons()).toEqual(expected));
  });

  it('offers nothing on a deleted account', async () => {
    userApi(
      account({
        status: 'DELETED',
        firstName: undefined,
        lastName: undefined,
        email: undefined,
        phone: undefined,
        roles: [],
      }),
    );
    renderAdminUsers(PAGE);

    expect(await screen.findByRole('heading', { level: 1, name: text.noName })).toBeInTheDocument();
    await screen.findByRole('heading', { name: text.orders.title });
    expect(actionButtons()).toEqual([]);
  });

  it("offers nothing on the admin's own account", async () => {
    await open(account({ roles: ['ADMIN'] }), { id: USER_ID });

    expect(await screen.findByText(text.detail.own)).toBeInTheDocument();
    expect(actionButtons()).toEqual([]);
  });

  it('bans with a reason and shows the new state', async () => {
    const { state, user } = await open(account());
    const bodies: unknown[] = [];
    server.use(
      http.post(`${ONE}/ban`, async ({ request }) => {
        bodies.push(await request.json());
        state.user = account({ status: 'BANNED', ban });
        return new HttpResponse(null, { status: 204 });
      }),
    );
    await waitFor(() => expect(actionButtons()).toContain(text.ban.button));

    await user.click(button(text.ban.button));
    const dialog = screen.getByRole('dialog', { name: text.ban.title });
    await user.type(within(dialog).getByLabelText(text.ban.reason), 'ab');
    await user.click(within(dialog).getByRole('button', { name: text.ban.confirm }));
    expect(await within(dialog).findByText(tr.validation.Size)).toBeInTheDocument();
    expect(bodies).toEqual([]);
    await user.type(within(dialog).getByLabelText(text.ban.reason), 'c ');
    await user.click(within(dialog).getByRole('button', { name: text.ban.confirm }));

    expect(await screen.findByText(text.ban.done)).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(bodies).toEqual([{ reason: 'abc' }]);
    expect(actionButtons()).toEqual([text.unban.button]);
    // The ban cancels the unpaid order.
    expect(ordersAsked.length).toBeGreaterThan(1);
  });

  it.each([
    ['unban', 'delete', 'ban', account({ status: 'BANNED', ban }), account()],
    ['grantAdmin', 'put', 'admin-role', account(), account({ roles: ['ADMIN', 'CUSTOMER'] })],
    ['revokeAdmin', 'delete', 'admin-role', account({ roles: ['ADMIN'] }), account()],
  ] as const)('asks before %s', async (step, method, path, before, after) => {
    const { state, user } = await open(before);
    let calls = 0;
    server.use(
      http[method](`${ONE}/${path}`, () => {
        calls += 1;
        state.user = after;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    await waitFor(() => expect(actionButtons()).toContain(text[step].button));

    await user.click(button(text[step].button));
    const dialog = screen.getByRole('alertdialog', { name: text[step].title });
    expect(calls).toBe(0);
    await user.click(within(dialog).getByRole('button', { name: text[step].confirm }));

    expect(await screen.findByText(text[step].done)).toBeInTheDocument();
    expect(calls).toBe(1);
    expect(actionButtons()).not.toContain(text[step].button);
  });

  it('reloads the account if another admin was faster', async () => {
    const { state, user } = await open(account());
    server.use(
      http.put(`${ONE}/admin-role`, () => {
        state.user = account({ status: 'BANNED', ban });
        return problem(409, 'USER_STATUS_CONFLICT');
      }),
    );
    await waitFor(() => expect(actionButtons()).toContain(text.grantAdmin.button));

    await user.click(button(text.grantAdmin.button));
    await user.click(
      within(screen.getByRole('alertdialog')).getByRole('button', {
        name: text.grantAdmin.confirm,
      }),
    );

    expect(
      await screen.findByText(`${tr.errors.USER_STATUS_CONFLICT} ${text.reloaded}`),
    ).toBeInTheDocument();
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    expect(actionButtons()).toEqual([text.unban.button]);
  });

  it('keeps the dialog open if the ban failed', async () => {
    const { user } = await open(account());
    server.use(http.post(`${ONE}/ban`, () => problem(403, 'AUTH_ACCESS_DENIED')));
    await waitFor(() => expect(actionButtons()).toContain(text.ban.button));

    await user.click(button(text.ban.button));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText(text.ban.reason), 'Sahte sipariş');
    await user.click(within(dialog).getByRole('button', { name: text.ban.confirm }));

    expect(await within(dialog).findByText(tr.errors.AUTH_ACCESS_DENIED)).toBeInTheDocument();
  });

  it('says that there is no such account', async () => {
    server.use(http.get(ONE, () => problem(404, 'RESOURCE_NOT_FOUND')));
    renderAdminUsers(PAGE);

    expect(await screen.findByText(text.detail.notFound)).toBeInTheDocument();
  });

  it('asks nothing for an address that is no id', async () => {
    // Any request without a handler fails the test.
    renderAdminUsers('/admin/uyeler/..%2Fme');

    expect(await screen.findByText(text.detail.notFound)).toBeInTheDocument();
  });
});
