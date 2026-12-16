import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http } from 'msw';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { getGetCartQueryKey } from '@/shared/api/generated/endpoints/cart/cart';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import { customerApi, home, NUMBER, order, orderApi, renderCheckout } from '../test-utils';

const text = tr.checkout.result;
const PATH = `/odeme/sonuc?siparis=${NUMBER}`;
const title = (name: string) => screen.findByRole('heading', { level: 1, name });

describe('ResultPage', () => {
  beforeAll(() => import('./ResultPage'), 30_000);
  beforeEach(() => void customerApi([home]));
  afterEach(() => vi.useRealTimers());

  it('thanks for a paid order and looks at the cart again', async () => {
    orderApi(
      order({
        status: 'PAID',
        payment: { state: 'PAID', cardLast4: '0008', cardAssociation: 'MASTER_CARD' },
      }),
    );
    const { queryClient } = renderCheckout(PATH);
    const invalidate = vi.spyOn(queryClient, 'invalidateQueries');

    expect(await title(text.paidTitle)).toBeInTheDocument();
    expect(await screen.findByText(/Teşekkürler Deniz! .*deniz@example\.com/)).toBeInTheDocument();
    expect(screen.getByText('Mastercard •••• 0008')).toBeInTheDocument();
    expect(screen.getByText('₺349,00')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: tr.checkout.ordersLink })).toHaveAttribute(
      'href',
      '/hesabim/siparisler',
    );
    expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: getGetCartQueryKey() });
  });

  it('keeps asking while the bank has not answered, for a minute', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const api = orderApi(order({ payment: { state: 'PROCESSING' } }));
    renderCheckout(PATH);
    expect(await title(text.processingTitle)).toBeInTheDocument();
    expect(screen.getByText(text.doNotPayAgain)).toBeInTheDocument();

    await act(() => vi.advanceTimersByTimeAsync(10_000));
    expect(api.calls).toBeGreaterThanOrEqual(3);
    await act(() => vi.advanceTimersByTimeAsync(60_000));
    expect(await screen.findByText(text.processingPaused)).toBeInTheDocument();
    const calls = api.calls;
    await act(() => vi.advanceTimersByTimeAsync(20_000));
    expect(api.calls).toBe(calls);

    api.current = order({ status: 'PAID', payment: { state: 'PAID' } });
    await userEvent
      .setup({ advanceTimers: vi.advanceTimersByTime })
      .click(screen.getByRole('button', { name: text.refresh }));
    expect(await title(text.paidTitle)).toBeInTheDocument();
  });

  it('gives the reason of a failed payment and the way to try again', async () => {
    orderApi(order({ payment: { state: 'AWAITING', lastFailure: 'THREEDS_FAILED' } }));
    renderCheckout(PATH);

    expect(await title(text.failedTitle)).toBeInTheDocument();
    expect(screen.getByText(tr.paymentFailure.THREEDS_FAILED)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: text.retry })).toHaveAttribute(
      'href',
      `/odeme/kart/${NUMBER}`,
    );
  });

  it.each([
    ['EXPIRED', text.expiredTitle],
    ['CANCELLED', text.cancelledTitle],
  ] as const)('says that nothing was charged for an order that is %s', async (status, name) => {
    orderApi(order({ status, payment: { state: 'CLOSED' } }));
    renderCheckout(PATH);

    expect(await title(name)).toBeInTheDocument();
    expect(screen.getByText(text.notCharged)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: text.restart })).toHaveAttribute(
      'href',
      '/odeme/adres',
    );
  });

  it('offers no second try once the time is up', async () => {
    orderApi(order({ reservedUntil: new Date(Date.now() - 1_000).toISOString() }));
    renderCheckout(PATH);
    expect(await title(text.expiredTitle)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: text.retry })).not.toBeInTheDocument();
  });

  it('points to the orders without a known order number', async () => {
    server.use(http.get(`${API}/orders/:number`, () => problem(404, 'RESOURCE_NOT_FOUND')));
    const { router } = renderCheckout('/odeme/sonuc');
    expect(await title(text.missingTitle)).toBeInTheDocument();
    await act(() => router.navigate(PATH));
    await waitFor(() => expect(screen.getByText(text.missingText)).toBeInTheDocument());
  });
});
