import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { OrderSummaryResponse } from '@/shared/api/generated/model';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import { renderAccount } from '../test-utils';

const text = tr.account.orders;

const summary = (overrides: Partial<OrderSummaryResponse> = {}): OrderSummaryResponse => ({
  number: 'KV-2026-000001',
  placedAt: '2026-12-16T11:32:00Z',
  status: 'PAID',
  grandTotal: '767.00',
  itemCount: 2,
  ...overrides,
});

/** Answers `GET /orders` with the given pages. */
function ordersApi(...pages: OrderSummaryResponse[][]) {
  server.use(
    http.get(`${API}/orders`, ({ request }) => {
      const number = Number(new URL(request.url).searchParams.get('page'));
      return HttpResponse.json({
        content: pages[number] ?? [],
        page: { number, size: 10, totalElements: pages.flat().length, totalPages: pages.length },
      });
    }),
  );
}

const rows = () => screen.getAllByRole('listitem');

describe('OrdersPage', () => {
  beforeAll(() => import('./OrdersPage'), 30_000);

  it('shows the empty state with a way to the shop', async () => {
    ordersApi();
    renderAccount('/hesabim/siparisler');

    expect(
      await screen.findByRole('heading', { level: 3, name: text.emptyTitle }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: text.title })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: text.browse })).toHaveAttribute('href', '/');
  });

  it('lists number, date, status and total, with a link to the order', async () => {
    ordersApi([summary(), summary({ number: 'KV-2026-000000', status: 'DELIVERED' })]);
    renderAccount('/hesabim/siparisler');

    const link = await screen.findByRole('link', { name: '#KV-2026-000001' });
    expect(link).toHaveAttribute('href', '/hesabim/siparisler/KV-2026-000001');
    const [first, second] = rows();
    expect(within(first!).getByText('16 Aralık 2026')).toBeInTheDocument();
    expect(within(first!).getByText(tr.order.status.PAID)).toBeInTheDocument();
    expect(within(first!).getByText('₺767,00')).toBeInTheDocument();
    expect(within(second!).getByText(tr.order.status.DELIVERED)).toBeInTheDocument();
    expect(
      screen.queryByRole('link', { name: new RegExp(text.completePayment) }),
    ).not.toBeInTheDocument();
  });

  it('leads an order awaiting payment to the card page', async () => {
    ordersApi([summary({ status: 'PENDING_PAYMENT' })]);
    renderAccount('/hesabim/siparisler');

    expect(
      await screen.findByRole('link', { name: `${text.completePayment}: #KV-2026-000001` }),
    ).toHaveAttribute('href', '/odeme/kart/KV-2026-000001');
  });

  it('adds the older orders on request', async () => {
    ordersApi([summary()], [summary({ number: 'KV-2026-000000' })]);
    renderAccount('/hesabim/siparisler');

    await userEvent.click(await screen.findByRole('button', { name: text.loadMore }));

    expect(await screen.findByRole('link', { name: '#KV-2026-000000' })).toBeInTheDocument();
    expect(rows()).toHaveLength(2);
    expect(screen.queryByRole('button', { name: text.loadMore })).not.toBeInTheDocument();
  });

  it('says that the list could not be loaded and tries again', async () => {
    server.use(http.get(`${API}/orders`, () => problem(429, 'RATE_LIMITED')));
    renderAccount('/hesabim/siparisler');

    expect(await screen.findByText(text.loadFailed)).toBeInTheDocument();
    ordersApi([summary()]);
    await userEvent.click(screen.getByRole('button', { name: tr.common.retry }));

    expect(await screen.findByRole('link', { name: '#KV-2026-000001' })).toBeInTheDocument();
  });
});
