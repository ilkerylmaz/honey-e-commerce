import { fireEvent, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import { type DashboardResponse, OrderStatus } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, problem, signedInHandlers } from '@/test/auth';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { adminDashboardRoutes } from '../routes';

const text = trAdmin.adminDashboard;
const PRODUCT_ID = '11111111-2222-3333-4444-555555555555';

/** 19 November to 18 December 2026; only the last two days have sales. */
const days = Array.from({ length: 30 }, (_, index) => ({
  day: new Date(Date.UTC(2026, 10, 19 + index)).toISOString().slice(0, 10),
  revenue: '0.00',
  orderCount: 0,
}));
days[28] = { day: '2026-12-17', revenue: '1250.50', orderCount: 3 };
days[29] = { day: '2026-12-18', revenue: '100.00', orderCount: 1 };

function dashboard(overrides: Partial<DashboardResponse> = {}): DashboardResponse {
  return {
    periods: {
      today: { revenue: '100.00', orderCount: 1, averageOrder: '100.00' },
      last7Days: { revenue: '1350.50', orderCount: 4, averageOrder: '337.63' },
      last30Days: { revenue: '1350.50', orderCount: 4, averageOrder: '337.63' },
    },
    dailyRevenue: days,
    statusCounts: Object.values(OrderStatus).map((status) => ({
      status,
      count: status === 'PAID' ? 4 : 0,
    })),
    attention: { toPrepare: 4, toShip: 0, openRefunds: 1 },
    topVariants: [
      {
        variantId: 'v1',
        productName: 'Kestane Balı',
        weightGrams: 450,
        packaging: 'GLASS',
        quantity: 7,
        revenue: '2513.00',
      },
    ],
    lowStock: {
      total: 12,
      variants: [
        {
          variantId: 'v2',
          productId: PRODUCT_ID,
          sku: 'POL-100',
          productName: 'Polen',
          weightGrams: 100,
          stockQuantity: 0,
          lowStockThreshold: 5,
        },
        {
          variantId: 'v3',
          productId: PRODUCT_ID,
          sku: 'POL-250',
          productName: 'Polen',
          weightGrams: 250,
          stockQuantity: 3,
          lowStockThreshold: 5,
        },
      ],
    },
    recentOrders: [
      {
        number: 'KV-2026-000007',
        placedAt: '2026-12-18T11:32:00Z',
        status: 'PAID',
        grandTotal: '100.00',
      },
    ],
    ...overrides,
  };
}

function open(
  answer: DashboardResponse,
  permissions: string[] = ['order:manage', 'catalog:write'],
) {
  server.use(
    ...signedInHandlers({ roles: ['ADMIN'], permissions: ['dashboard:read', ...permissions] }),
    http.get(`${API}/admin/dashboard`, () => HttpResponse.json(answer)),
  );
  useAuthStore.setState({ accessToken: 'access-token', status: 'authenticated' });
  return renderRoutes([{ path: '/admin', children: adminDashboardRoutes }], '/admin');
}

const section = (name: string) => screen.findByRole('region', { name });

describe('DashboardPage', () => {
  beforeAll(() => import('./DashboardPage'), 30_000);

  it('leads to what waits for the admin', async () => {
    open(dashboard());

    const attention = await section(text.attention.title);
    const link = (name: string) => within(attention).findByRole('link', { name });
    expect(await link(text.attention.toPrepare)).toHaveAttribute(
      'href',
      '/admin/siparisler?status=PAID',
    );
    expect(await link(text.attention.toShip)).toHaveAttribute(
      'href',
      '/admin/siparisler?status=PREPARING',
    );
    expect(await link(text.attention.openRefunds)).toHaveAttribute(
      'href',
      '/admin/siparisler?refund=open',
    );
    expect(
      within(attention)
        .getAllByRole('listitem')
        .map((item) => item.textContent),
    ).toEqual([
      `4${text.attention.toPrepare}`,
      `0${text.attention.toShip}`,
      `1${text.attention.openRefunds}`,
    ]);
  });

  it('shows the periods, without an average where nothing was sold', async () => {
    const answer = dashboard();
    answer.periods.today = { revenue: '0.00', orderCount: 0 };
    open(answer);

    const [today, week] = within(await section(text.periods.title)).getAllByRole('listitem');
    expect(today).toHaveTextContent('Bugün₺0,000 sipariş');
    expect(today).not.toHaveTextContent('ortalama');
    expect(week).toHaveTextContent('Son 7 gün₺1.350,504 sipariş · ortalama ₺337,63');
  });

  it('reads the chart with the keyboard', async () => {
    const user = userEvent.setup();
    open(dashboard());

    const chart = await screen.findByRole('slider', { name: text.revenue.day });
    expect(screen.queryByTestId('chart-readout')).not.toBeInTheDocument();
    chart.focus();
    expect(chart).toHaveAttribute('aria-valuetext', '18 Aralık 2026: ₺100,00 · 1 sipariş');
    expect(await screen.findByTestId('chart-readout')).toHaveTextContent(
      '₺100,00 · 1 sipariş 18 Ara',
    );

    await user.keyboard('{ArrowLeft}');
    expect(chart).toHaveAttribute('aria-valuetext', '17 Aralık 2026: ₺1.250,50 · 3 sipariş');
    expect(chart).toHaveAttribute('aria-valuenow', '29');
    await user.keyboard('{Home}{ArrowLeft}');
    expect(chart).toHaveAttribute('aria-valuetext', '19 Kasım 2026: ₺0,00 · 0 sipariş');
    await user.keyboard('{End}{ArrowRight}');
    expect(chart).toHaveAttribute('aria-valuenow', '30');

    await user.keyboard('{Escape}');
    expect(screen.queryByTestId('chart-readout')).not.toBeInTheDocument();
  });

  it('shows a day under the pointer', async () => {
    open(dashboard());

    const chart = await screen.findByRole('slider', { name: text.revenue.day });
    fireEvent.pointerEnter(chart.querySelectorAll('g')[28]!);
    expect(screen.getByTestId('chart-readout')).toHaveTextContent('₺1.250,50 · 3 sipariş 17 Ara');
    fireEvent.pointerLeave(chart);
    expect(screen.queryByTestId('chart-readout')).not.toBeInTheDocument();
  });

  it('has the figures of the chart in a table too', async () => {
    const user = userEvent.setup();
    open(dashboard());

    await user.click(await screen.findByText(text.revenue.asTable));
    const rows = within(screen.getByRole('table', { name: text.revenue.title })).getAllByRole(
      'row',
    );
    expect(rows).toHaveLength(31);
    expect(rows[1]).toHaveTextContent('18 Aralık 20261₺100,00');
    expect(rows[30]).toHaveTextContent('19 Kasım 20260₺0,00');
  });

  it('lists best sellers, low stock, recent orders and states', async () => {
    open(dashboard());

    expect(within(await section(text.top.title)).getByRole('listitem')).toHaveTextContent(
      'Kestane Balı7 adet450 g · Cam₺2.513,00',
    );

    const stock = await section(text.stock.title);
    expect(stock).toHaveTextContent('Satıştaki 12 ürün boyutunun');
    const [soldOut, few] = within(stock).getAllByRole('listitem');
    expect(soldOut).toHaveTextContent('Tükendi100 g · POL-100Uyarı sınırı 5');
    expect(few).toHaveTextContent('3 adet kaldı');
    expect((await within(stock).findAllByRole('link'))[0]).toHaveAttribute(
      'href',
      `/admin/urunler/${PRODUCT_ID}`,
    );

    const recent = await section(text.recent.title);
    expect(within(recent).getByRole('link', { name: '#KV-2026-000007' })).toHaveAttribute(
      'href',
      '/admin/siparisler/KV-2026-000007',
    );
    expect(within(recent).getByRole('listitem')).toHaveTextContent('₺100,00');

    const states = within(await section(text.statuses.title)).getAllByRole('listitem');
    expect(states).toHaveLength(8);
    expect(states[1]).toHaveTextContent(`${tr.order.status.PAID}4`);
  });

  it('links only to pages this admin may open', async () => {
    open(dashboard(), ['user:manage']);

    expect(await section(text.recent.title)).toHaveTextContent('#KV-2026-000007');
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });

  it('says so when there is nothing yet', async () => {
    const none = { revenue: '0.00', orderCount: 0 };
    open(
      dashboard({
        periods: { today: none, last7Days: none, last30Days: none },
        dailyRevenue: days.map(({ day }) => ({ day, ...none })),
        topVariants: [],
        lowStock: { total: 0, variants: [] },
        recentOrders: [],
      }),
    );

    expect(await section(text.revenue.title)).toHaveTextContent(text.revenue.empty);
    expect(screen.queryByRole('slider')).not.toBeInTheDocument();
    expect(await section(text.top.title)).toHaveTextContent(text.top.empty);
    expect(await section(text.stock.title)).toHaveTextContent(text.stock.empty);
    expect(await section(text.recent.title)).toHaveTextContent(text.recent.empty);
  });

  it('offers to load again after a failure', async () => {
    const user = userEvent.setup();
    open(dashboard());
    server.use(
      http.get(`${API}/admin/dashboard`, () => problem(400, 'VALIDATION_FAILED'), { once: true }),
    );

    expect(await screen.findByText(text.loadFailed)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: tr.common.retry }));
    expect(await section(text.periods.title)).toBeInTheDocument();
  });
});
