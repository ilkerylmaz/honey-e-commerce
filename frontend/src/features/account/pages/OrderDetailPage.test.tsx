import { screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { OrderResponse } from '@/shared/api/generated/model';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import { renderAccount } from '../test-utils';

const text = tr.account.orders.detail;
const NUMBER = 'KV-2026-000001';
const PATH = `/hesabim/siparisler/${NUMBER}`;
const minutesFromNow = (minutes: number) => new Date(Date.now() + minutes * 60_000).toISOString();

const address = {
  fullName: 'Deniz Kaya',
  phone: '+905321234567',
  cityName: 'İstanbul',
  districtName: 'Kadıköy',
  addressLine: 'Moda Mah. Örnek Sok. No: 12',
};

/** A paid order; the overrides make the other states. */
function order(overrides: Partial<OrderResponse> = {}): OrderResponse {
  return {
    number: NUMBER,
    status: 'PAID',
    placedAt: '2026-12-16T11:32:00Z',
    paidAt: '2026-12-16T11:33:00Z',
    reservedUntil: '2026-12-16T11:47:00Z',
    items: [
      {
        productName: 'Kestane Balı',
        productSlug: 'kestane-bali',
        weightGrams: 450,
        unitPrice: '359.00',
        quantity: 2,
        lineTotal: '718.00',
      },
    ],
    subtotal: '718.00',
    shippingFee: '49.00',
    taxTotal: '15.00',
    grandTotal: '767.00',
    shippingAddress: address,
    billingAddress: address,
    payment: { state: 'PAID', cardLast4: '2187', cardAssociation: 'VISA' },
    ...overrides,
  };
}

const unpaid = (overrides: Partial<OrderResponse>) =>
  order({ status: 'PENDING_PAYMENT', paidAt: undefined, ...overrides });

function orderApi(response: OrderResponse) {
  server.use(http.get(`${API}/orders/:number`, () => HttpResponse.json(response)));
}

const title = () => screen.findByRole('heading', { level: 2, name: `Sipariş #${NUMBER}` });
const payLink = () => screen.queryByRole('link', { name: tr.account.orders.completePayment });
const loaded = () => screen.findByRole('heading', { level: 3, name: text.status });

describe('OrderDetailPage', () => {
  beforeAll(() => import('./OrderDetailPage'), 30_000);

  it('shows the lines, addresses, totals and status of an order', async () => {
    orderApi(order({ customerNote: 'Zil çalışmıyor.' }));
    renderAccount(PATH);

    await loaded();
    expect(await title()).toBeInTheDocument();
    expect(screen.getByText(tr.order.status.PAID)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Kestane Balı' })).toHaveAttribute(
      'href',
      '/urun/kestane-bali',
    );
    expect(screen.getByText(text.billingSame)).toBeInTheDocument();
    expect(screen.getAllByText('Deniz Kaya · 0532 123 45 67')).toHaveLength(2);
    expect(screen.getByText('Zil çalışmıyor.')).toBeInTheDocument();
    expect(screen.getByText('Visa •••• 2187')).toBeInTheDocument();
    expect(screen.getByText('₺49,00')).toBeInTheDocument();
    expect(screen.getByText('₺767,00')).toBeInTheDocument();
    expect(screen.getByText(text.paid)).toBeInTheDocument();
    expect(payLink()).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: text.contact })).toHaveAttribute('href', '/iletisim');
    expect(screen.getByRole('link', { name: tr.account.orders.title })).toHaveAttribute(
      'href',
      '/hesabim/siparisler',
    );
  });

  it('offers the payment of a waiting order, with the last refusal', async () => {
    orderApi(
      unpaid({
        reservedUntil: minutesFromNow(10),
        payment: { state: 'AWAITING', lastFailure: 'INSUFFICIENT_FUNDS' },
      }),
    );
    renderAccount(PATH);

    await loaded();
    expect(payLink()).toHaveAttribute('href', `/odeme/kart/${NUMBER}`);
    expect(screen.getByText(tr.paymentFailure.INSUFFICIENT_FUNDS)).toBeInTheDocument();
    expect(screen.queryByText(text.paid)).not.toBeInTheDocument();
  });

  it.each([
    ['its time is up', unpaid({ payment: { state: 'AWAITING' } }), text.timeUp],
    [
      'the bank has not answered',
      unpaid({ reservedUntil: minutesFromNow(10), payment: { state: 'PROCESSING' } }),
      text.processing,
    ],
    [
      'it expired',
      unpaid({ status: 'EXPIRED', payment: { state: 'CLOSED' } }),
      text.statusText.EXPIRED,
    ],
    [
      'it was cancelled',
      unpaid({ status: 'CANCELLED', payment: { state: 'CLOSED' } }),
      text.statusText.CANCELLED,
    ],
  ])('offers no payment when %s', async (_case, response, message) => {
    orderApi(response);
    renderAccount(PATH);

    await loaded();
    expect(screen.getByText(message)).toBeInTheDocument();
    expect(payLink()).not.toBeInTheDocument();
  });

  it('shows the carrier, the tracking number and when the parcel arrived', async () => {
    orderApi(
      order({
        status: 'DELIVERED',
        shipment: {
          carrier: 'Yurtiçi',
          trackingNumber: 'YK123',
          shippedAt: '2026-12-17T09:00:00Z',
        },
        deliveredAt: '2026-12-18T10:30:00Z',
      }),
    );
    renderAccount(PATH);

    await loaded();
    expect(screen.getByText('Kargo firması: Yurtiçi')).toBeInTheDocument();
    expect(screen.getByText('Takip numarası: YK123')).toBeInTheDocument();
    expect(screen.getByText('17 Aralık 2026 12:00')).toBeInTheDocument();
    expect(screen.getByText('18 Aralık 2026 13:30')).toBeInTheDocument();
    expect(screen.queryByText(text.refunded)).not.toBeInTheDocument();
  });

  it('shows a parcel without details', async () => {
    orderApi(order({ status: 'SHIPPED', shipment: { shippedAt: '2026-12-17T09:00:00Z' } }));
    renderAccount(PATH);

    await loaded();
    // The state and the step.
    expect(screen.getAllByText(text.shipped)).toHaveLength(2);
    expect(screen.queryByText(/Takip numarası/)).not.toBeInTheDocument();
  });

  it('says what went back to which card', async () => {
    orderApi(order({ status: 'CANCELLED', refundedAt: '2026-12-17T09:00:00Z' }));
    renderAccount(PATH);

    await loaded();
    expect(screen.getByText('₺767,00 kartına iade edildi (Visa •••• 2187).')).toBeInTheDocument();
  });

  it('says that there is no such order', async () => {
    server.use(http.get(`${API}/orders/:number`, () => problem(404, 'RESOURCE_NOT_FOUND')));
    renderAccount(PATH);

    expect(
      await screen.findByRole('heading', { level: 2, name: text.notFoundTitle }),
    ).toBeInTheDocument();
    expect(screen.getByText(text.notFound)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: tr.account.orders.title })).toBeInTheDocument();
  });

  it('says that the order could not be loaded', async () => {
    server.use(http.get(`${API}/orders/:number`, () => problem(429, 'RATE_LIMITED')));
    renderAccount(PATH);

    expect(await screen.findByText(text.loadFailed)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: tr.common.retry })).toBeInTheDocument();
  });
});
