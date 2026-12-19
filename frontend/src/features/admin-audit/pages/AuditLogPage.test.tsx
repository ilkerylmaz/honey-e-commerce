import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type { AuditLogResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, problem, signedInHandlers } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { adminAuditRoutes } from '../routes';

const text = trAdmin.adminAudit;
const LOGS_API = `${API}/admin/audit-logs`;
const PAGE = '/admin/islem-kayitlari';
const ADMIN_ID = '99999999-0000-0000-0000-000000000000';
const ORDER_ID = '11111111-2222-3333-4444-555555555555';
const ALL = ['order:manage', 'catalog:write', 'user:manage'];

const shipped: AuditLogResponse = {
  id: 'a',
  createdAt: '2026-12-18T10:30:00Z',
  actorUserId: ADMIN_ID,
  actorEmail: 'yonetici@example.com',
  action: 'ORDER_SHIPPED',
  entityType: 'ORDER',
  entityId: ORDER_ID,
  entityLabel: 'KV-2026-000007',
  before: { status: 'PREPARING' },
  after: { status: 'SHIPPED', carrier: 'Arı Kargo', trackingNumber: 'TR1' },
  ip: '203.0.113.9',
};

const log = (overrides: Partial<AuditLogResponse>): AuditLogResponse => ({
  ...shipped,
  ...overrides,
});

describe('AuditLogPage', () => {
  let asked: URLSearchParams[];

  function listApi(content: AuditLogResponse[], totalPages = 1) {
    server.use(
      http.get(LOGS_API, ({ request }) => {
        asked.push(new URL(request.url).searchParams);
        return HttpResponse.json({
          content,
          page: { number: 0, size: 20, totalElements: content.length, totalPages },
        });
      }),
    );
  }

  function render(path = PAGE, permissions = ALL) {
    server.use(
      ...signedInHandlers({
        id: ADMIN_ID,
        roles: ['ADMIN'],
        permissions: ['dashboard:read', 'audit:read', ...permissions],
      }),
    );
    useAuthStore.setState({ accessToken: 'access-token', status: 'authenticated' });
    return renderRoutes([{ path: '/admin', children: adminAuditRoutes }], path);
  }

  const lastAsked = () => Object.fromEntries(asked.at(-1) ?? []);
  const rows = async () =>
    [...(await screen.findByRole('list', { name: text.title })).children] as HTMLElement[];
  const open = async (row: HTMLElement) => {
    const button = within(row).getByRole('button');
    await userEvent.click(button);
    expect(button).toHaveAttribute('aria-expanded', 'true');
  };

  beforeAll(() => import('./AuditLogPage'), 30_000);
  beforeEach(() => {
    asked = [];
  });

  it('lists who changed what', async () => {
    listApi([shipped, log({ id: 'b', actorEmail: undefined, action: 'REFUND_RETRIED' })]);
    render();

    const [first, second] = await rows();
    expect(first).toHaveTextContent('18 Aralık 2026 13:30');
    expect(first).toHaveTextContent('yonetici@example.com');
    expect(first).toHaveTextContent(text.action.ORDER_SHIPPED);
    expect(first).toHaveTextContent(`${text.entityType.ORDER} #KV-2026-000007`);
    expect(second).toHaveTextContent(text.adminDeleted);
    expect(second).toHaveTextContent(text.action.REFUND_RETRIED);
    expect(lastAsked()).toEqual({ page: '0', size: '20' });
  });

  it('opens a row to show what was before and after', async () => {
    listApi([shipped]);
    render();

    const [row] = await rows();
    expect(row).not.toHaveTextContent('Arı Kargo');
    await open(row!);

    const status = within(row!).getByText(text.field.status).closest('li');
    expect(status).toHaveTextContent(
      `${text.before}${tr.order.status.PREPARING}${text.after}${tr.order.status.SHIPPED}`,
    );
    const carrier = within(row!).getByText(text.field.carrier).closest('li');
    expect(carrier).toHaveTextContent(`${text.before}${text.emptyValue}${text.after}Arı Kargo`);
    expect(row).toHaveTextContent(`${text.ip}: 203.0.113.9`);

    await userEvent.click(within(row!).getByRole('button'));
    expect(row).not.toHaveTextContent('Arı Kargo');
  });

  it('shows every kind of value in words', async () => {
    listApi([
      log({
        action: 'VARIANT_CREATED',
        entityType: 'VARIANT',
        entityLabel: 'BAL-1 · Kestane Balı',
        ip: undefined,
        before: {},
        after: { price: '349.90', stockQuantity: 0, isActive: false, packaging: 'GLASS' },
      }),
      log({
        id: 'b',
        action: 'ADMIN_ROLE_GRANTED',
        entityType: 'USER',
        entityLabel: undefined,
        before: { roles: [], status: 'ACTIVE' },
        after: { roles: ['ADMIN', 'CUSTOMER'], status: 'BANNED' },
      }),
      log({
        id: 'c',
        action: 'REFUND_RESOLVED',
        before: { refundStatus: 'PENDING' },
        after: { refundStatus: 'FAILED', failureCode: 'MARKED_NOT_REFUNDED', amount: '249.00' },
      }),
    ]);
    render();

    const [variant, user, refund] = await rows();
    await open(variant!);
    // Nothing was there before, so there is nothing to compare with.
    expect(within(variant!).queryByText(text.before)).not.toBeInTheDocument();
    expect(variant).toHaveTextContent('₺349,90');
    expect(within(variant!).getByText(text.field.stockQuantity).closest('li')).toHaveTextContent(
      `${text.after}0`,
    );
    expect(within(variant!).getByText(text.field.isActive).closest('li')).toHaveTextContent(
      text.no,
    );
    expect(variant).toHaveTextContent(tr.product.packaging.GLASS);
    expect(variant).not.toHaveTextContent(text.ip);

    await open(user!);
    const roles = within(user!).getByText(text.field.roles).closest('li');
    expect(roles).toHaveTextContent(text.emptyValue);
    expect(roles).toHaveTextContent(trAdmin.adminUsers.role.ADMIN);
    expect(user).toHaveTextContent(trAdmin.adminUsers.status.BANNED);

    await open(refund!);
    expect(refund).toHaveTextContent(trAdmin.adminOrders.refund.status.FAILED);
    expect(refund).toHaveTextContent(trAdmin.adminOrders.refund.failure.MARKED_NOT_REFUNDED);
    expect(refund).toHaveTextContent('₺249,00');
  });

  it('shows names it does not know as they are', async () => {
    listApi([
      log({
        action: 'COUPON_CREATED',
        entityType: 'COUPON',
        entityLabel: 'YAZ10',
        before: {},
        after: { rate: 10, status: 'OPEN', toString: 'x', rules: { min: 1 } },
      }),
    ]);
    render(`${PAGE}?action=COUPON_CREATED&type=COUPON`);

    const [row] = await rows();
    expect(row).toHaveTextContent('COUPON YAZ10');
    expect(row).toHaveTextContent('COUPON_CREATED');
    await open(row!);
    expect(within(row!).getByText('rate').closest('li')).toHaveTextContent('10');
    expect(within(row!).getByText('toString').closest('li')).toHaveTextContent('x');
    expect(row).toHaveTextContent('OPEN');
    expect(row).toHaveTextContent('{"min":1}');
    // The filters can show them too.
    expect(screen.getByLabelText(text.actionLabel)).toHaveValue('COUPON_CREATED');
    expect(screen.getByLabelText(text.entityTypeLabel)).toHaveValue('COUPON');
  });

  const entities = [
    shipped,
    log({ id: 'b', entityType: 'PRODUCT', entityId: 'p', entityLabel: 'Kestane Balı' }),
    log({ id: 'c', entityType: 'USER', entityId: 'u', entityLabel: undefined }),
    log({ id: 'd', entityType: 'CATEGORY', entityId: 'k', entityLabel: 'Ballar' }),
  ];

  it('links to the pages of orders, products and accounts', async () => {
    listApi(entities);
    render();

    const [order, product, user, category] = await rows();
    expect(within(order!).getByRole('link', { name: '#KV-2026-000007' })).toHaveAttribute(
      'href',
      '/admin/siparisler/KV-2026-000007',
    );
    expect(within(product!).getByRole('link', { name: 'Kestane Balı' })).toHaveAttribute(
      'href',
      '/admin/urunler/p',
    );
    expect(within(user!).getByRole('link', { name: text.userPage })).toHaveAttribute(
      'href',
      '/admin/uyeler/u',
    );
    expect(category).toHaveTextContent('Ballar');
    expect(within(category!).queryByRole('link', { name: 'Ballar' })).not.toBeInTheDocument();
  });

  it('links to no page the admin may not open', async () => {
    listApi(entities);
    render(PAGE, []);

    const [order, product, user] = await rows();
    expect(order).toHaveTextContent('#KV-2026-000007');
    for (const row of [order, product, user]) {
      // Only the filter by admin is left.
      expect(within(row!).getAllByRole('link')).toHaveLength(1);
    }
  });

  it('reads every filter from the address bar', async () => {
    listApi([shipped]);
    render(
      `${PAGE}?type=ORDER&action=ORDER_SHIPPED&from=2026-12-01&to=2026-12-18&admin=${ADMIN_ID}&entity=${ORDER_ID}&page=2`,
    );

    await rows();
    expect(lastAsked()).toEqual({
      entityType: 'ORDER',
      action: 'ORDER_SHIPPED',
      from: '2026-12-01',
      to: '2026-12-18',
      actorUserId: ADMIN_ID,
      entityId: ORDER_ID,
      page: '1',
      size: '20',
    });
    expect(screen.getByLabelText(text.entityTypeLabel)).toHaveValue('ORDER');
    expect(screen.getByLabelText(text.actionLabel)).toHaveValue('ORDER_SHIPPED');
    expect(screen.getByLabelText(text.from)).toHaveValue('2026-12-01');
    expect(screen.getByLabelText(text.to)).toHaveValue('2026-12-18');
    expect(
      screen.getByText('Yalnızca yonetici@example.com hesabının işlemleri gösteriliyor.'),
    ).toBeInTheDocument();
    expect(
      screen.getByText('Yalnızca KV-2026-000007 kaydının geçmişi gösteriliyor.'),
    ).toBeInTheDocument();
  });

  it('leaves out what the address bar can not mean', async () => {
    listApi([shipped]);
    render(`${PAGE}?type=order&action=A'B&from=2026-13-45&to=yarin&admin=../me&entity=1&page=-3`);

    await rows();
    expect(lastAsked()).toEqual({ page: '0', size: '20' });
  });

  it('keeps the filters in the address bar and starts again from the first page', async () => {
    const user = userEvent.setup();
    listApi([shipped], 4);
    const { router } = render(`${PAGE}?page=3`);
    const search = () => Object.fromEntries(new URLSearchParams(router.state.location.search));

    await rows();
    await user.selectOptions(screen.getByLabelText(text.entityTypeLabel), 'ORDER');
    await waitFor(() => expect(search()).toEqual({ type: 'ORDER' }));
    await user.selectOptions(screen.getByLabelText(text.actionLabel), 'REFUND_FAILED');
    await waitFor(() => expect(search()).toEqual({ type: 'ORDER', action: 'REFUND_FAILED' }));
    await user.click(await screen.findByRole('button', { name: trAdmin.admin.pagination.next }));
    await waitFor(() => expect(search()).toMatchObject({ action: 'REFUND_FAILED', page: '2' }));
    // An order has no product action: the list would stay empty.
    await user.selectOptions(screen.getByLabelText(text.entityTypeLabel), 'PRODUCT');
    await waitFor(() => expect(search()).toEqual({ type: 'PRODUCT' }));
  });

  it('narrows the list to one admin and to the history of one entity', async () => {
    const user = userEvent.setup();
    listApi([shipped]);
    const { router } = render(`${PAGE}?action=ORDER_SHIPPED&page=2`);
    const search = () => Object.fromEntries(new URLSearchParams(router.state.location.search));

    let [row] = await rows();
    await user.click(within(row!).getByRole('link', { name: /yonetici@example\.com/ }));
    await waitFor(() => expect(search()).toEqual({ action: 'ORDER_SHIPPED', admin: ADMIN_ID }));

    [row] = await rows();
    await open(row!);
    await user.click(within(row!).getByRole('link', { name: text.history }));
    await waitFor(() => expect(search()).toEqual({ type: 'ORDER', entity: ORDER_ID }));
    await waitFor(() =>
      expect(lastAsked()).toEqual({
        entityType: 'ORDER',
        entityId: ORDER_ID,
        page: '0',
        size: '20',
      }),
    );

    await user.click(screen.getByRole('button', { name: text.allEntities }));
    await waitFor(() => expect(router.state.location.search).toBe(''));
  });

  it('offers to clear the filters if nothing matches', async () => {
    const user = userEvent.setup();
    listApi([]);
    const { router } = render(`${PAGE}?admin=${ADMIN_ID}`);

    expect(await screen.findByText(text.noResults)).toBeInTheDocument();
    expect(screen.getByText(text.oneAdmin)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: text.clearFilters }));
    await waitFor(() => expect(router.state.location.search).toBe(''));
    expect(await screen.findByText(text.empty)).toBeInTheDocument();
  });

  it('says that the logs could not be loaded', async () => {
    server.use(http.get(LOGS_API, () => problem(400, 'VALIDATION_FAILED')));
    render();

    expect(await screen.findByText(text.loadFailed)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: tr.common.retry })).toBeInTheDocument();
  });
});
