import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type { AdminOrderSummaryResponse } from '@/shared/api/generated/model';
import { problem } from '@/test/auth';
import { server } from '@/test/server';
import { CUSTOMER_ID, NUMBER, ORDERS_API, renderAdminOrders, summary } from '../test-utils';

const text = trAdmin.adminOrders.list;
const LIST = '/admin/siparisler';

describe('OrderListPage', () => {
  let asked: URLSearchParams[];

  function listApi(content: AdminOrderSummaryResponse[], totalPages = 1) {
    server.use(
      http.get(ORDERS_API, ({ request }) => {
        asked.push(new URL(request.url).searchParams);
        return HttpResponse.json({
          content,
          page: { number: 0, size: 20, totalElements: content.length, totalPages },
        });
      }),
    );
  }

  const lastAsked = () => Object.fromEntries(asked.at(-1) ?? []);
  const rows = () => screen.findByRole('list', { name: text.title });

  beforeAll(() => import('./OrderListPage'), 30_000);
  beforeEach(() => {
    asked = [];
  });

  it('lists the orders and marks an open refund', async () => {
    listApi([
      summary(),
      summary({ number: 'KV-2026-000008', status: 'PREPARING', refundOpen: true }),
    ]);
    renderAdminOrders(LIST);

    const [first, second] = within(await rows()).getAllByRole('listitem');
    expect(within(first!).getByRole('link', { name: `#${NUMBER}` })).toHaveAttribute(
      'href',
      `${LIST}/${NUMBER}`,
    );
    expect(first).toHaveTextContent('Deniz Kaya');
    expect(first).toHaveTextContent('3 adet');
    expect(first).toHaveTextContent('₺767,00');
    expect(first).not.toHaveTextContent(text.refundOpen);
    expect(second).toHaveTextContent(text.refundOpen);
    expect(lastAsked()).toEqual({ page: '0', size: '20' });
  });

  it('reads every filter from the address bar', async () => {
    listApi([summary()]);
    renderAdminOrders(
      `${LIST}?q=kaya&status=PREPARING&from=2026-12-01&to=2026-12-18&refund=open&user=${CUSTOMER_ID}&page=2`,
    );

    await rows();
    expect(lastAsked()).toEqual({
      q: 'kaya',
      status: 'PREPARING',
      from: '2026-12-01',
      to: '2026-12-18',
      refundOpen: 'true',
      userId: CUSTOMER_ID,
      page: '1',
      size: '20',
    });
    expect(screen.getByLabelText(text.searchLabel)).toHaveValue('kaya');
    expect(screen.getByLabelText(text.status)).toHaveValue('PREPARING');
    expect(screen.getByLabelText(text.from)).toHaveValue('2026-12-01');
    expect(screen.getByLabelText(text.refundOpenOnly)).toBeChecked();
    expect(screen.getByText(text.oneCustomer)).toBeInTheDocument();
  });

  it('leaves out what the address bar can not mean', async () => {
    listApi([summary()]);
    renderAdminOrders(`${LIST}?q=k&status=LOST&from=2026-13-45&to=yarin&user=../me&page=-3`);

    await rows();
    expect(lastAsked()).toEqual({ page: '0', size: '20' });
  });

  it('keeps the filters in the address bar and starts again from the first page', async () => {
    const user = userEvent.setup();
    listApi([summary()], 4);
    const { router } = renderAdminOrders(`${LIST}?page=3`);
    const search = () => Object.fromEntries(new URLSearchParams(router.state.location.search));

    await rows();
    await user.selectOptions(screen.getByLabelText(text.status), 'PAID');
    await waitFor(() => expect(search()).toEqual({ status: 'PAID' }));
    await user.type(screen.getByLabelText(text.searchLabel), ' kaya {Enter}');
    await waitFor(() => expect(search()).toEqual({ status: 'PAID', q: 'kaya' }));
    await user.click(screen.getByLabelText(text.refundOpenOnly));
    await waitFor(() => expect(search()).toEqual({ status: 'PAID', q: 'kaya', refund: 'open' }));
    await user.click(screen.getByRole('button', { name: trAdmin.admin.pagination.next }));
    await waitFor(() => expect(search()).toMatchObject({ status: 'PAID', page: '2' }));
    await waitFor(() =>
      expect(lastAsked()).toEqual({
        q: 'kaya',
        status: 'PAID',
        refundOpen: 'true',
        page: '1',
        size: '20',
      }),
    );
  });

  it('goes back to the filters of before', async () => {
    const user = userEvent.setup();
    listApi([summary()]);
    const { router } = renderAdminOrders(`${LIST}?q=kaya`);
    await rows();
    await user.selectOptions(screen.getByLabelText(text.status), 'PAID');
    await waitFor(() => expect(lastAsked()).toMatchObject({ q: 'kaya', status: 'PAID' }));

    await act(() => router.navigate(-1));

    await waitFor(() => expect(screen.getByLabelText(text.status)).toHaveValue(''));
    expect(screen.getByLabelText(text.searchLabel)).toHaveValue('kaya');
    expect(router.state.location.search).toBe('?q=kaya');
  });

  it('waits for a whole year before it filters by day', async () => {
    listApi([summary()]);
    const { router } = renderAdminOrders(LIST);
    await rows();
    const from = screen.getByLabelText(text.from);

    fireEvent.change(from, { target: { value: '0202-12-01' } });
    expect(router.state.location.search).toBe('');
    fireEvent.change(from, { target: { value: '2026-12-01' } });
    await waitFor(() => expect(router.state.location.search).toBe('?from=2026-12-01'));
  });

  it('offers to clear the filters if nothing matches', async () => {
    const user = userEvent.setup();
    listApi([]);
    const { router } = renderAdminOrders(`${LIST}?status=SHIPPED&user=${CUSTOMER_ID}`);

    expect(await screen.findByText(text.noResults)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: text.clearFilters }));
    expect(await screen.findByText(text.empty)).toBeInTheDocument();
    expect(router.state.location.search).toBe('');
  });

  it('says that the orders could not be loaded', async () => {
    server.use(http.get(ORDERS_API, () => problem(400, 'VALIDATION_FAILED')));
    renderAdminOrders(LIST);

    expect(await screen.findByText(text.loadFailed)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: tr.common.retry })).toBeInTheDocument();
  });
});
