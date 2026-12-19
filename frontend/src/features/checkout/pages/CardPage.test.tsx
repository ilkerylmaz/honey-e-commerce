import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { OrderResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { useToastStore } from '@/shared/ui/toast-store';
import { API, problem } from '@/test/auth';
import { cartApi, chestnut, V1 } from '@/test/cart';
import { server } from '@/test/server';
import { openBankPage } from '../lib/open-bank-page';
import { customerApi, home, NUMBER, order, orderApi, renderCheckout } from '../test-utils';

vi.mock('../lib/open-bank-page', () => ({ openBankPage: vi.fn() }));

const text = tr.checkout.card;
const PATH = `/odeme/kart/${NUMBER}`;
const HTML = '<html>banka</html>';

const field = (name: string) => screen.getByRole<HTMLInputElement>('textbox', { name });
const pay = () => screen.getByRole('button', { name: 'Öde · ₺349,00' });
const values = () =>
  [text.holder, text.number, text.expiry, text.cvc].map((name) => field(name).value);

async function fillIn(user: ReturnType<typeof userEvent.setup>) {
  await user.type(await screen.findByRole('textbox', { name: text.holder }), 'Deniz Kaya');
  await user.type(field(text.number), '5528790000000008');
  await user.type(field(text.expiry), '1239');
  await user.type(field(text.cvc), '987');
}

function paymentApi(answer: () => Response | Promise<Response>) {
  const sent: { key: string | null; body: unknown }[] = [];
  server.use(
    http.post(`${API}/orders/${NUMBER}/payments`, async ({ request }) => {
      sent.push({ key: request.headers.get('Idempotency-Key'), body: await request.json() });
      return answer();
    }),
  );
  return sent;
}

describe('CardPage', () => {
  beforeAll(() => Promise.all([import('./CardPage'), import('./ResultPage')]), 30_000);
  beforeEach(() => {
    vi.mocked(openBankPage).mockReset().mockReturnValue(true);
    customerApi([home]);
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
  });

  it('sends the card once, clears the form and opens the bank’s page', async () => {
    orderApi(order());
    const sent = paymentApi(async () => {
      await delay(50);
      return HttpResponse.json({ threeDsHtml: HTML });
    });
    renderCheckout(PATH);
    const user = userEvent.setup();
    await fillIn(user);
    expect(values()).toEqual(['Deniz Kaya', '5528 7900 0000 0008', '12 / 39', '987']);
    await user.dblClick(pay());

    await waitFor(() => expect(openBankPage).toHaveBeenCalledExactlyOnceWith(HTML));
    expect(sent).toHaveLength(1);
    expect(sent[0]!.key).toMatch(/^[0-9a-f-]{36}$/);
    expect(sent[0]!.body).toEqual({
      cardHolderName: 'Deniz Kaya',
      cardNumber: '5528790000000008',
      expireMonth: '12',
      expireYear: '2039',
      cvc: '987',
    });
    expect(values()).toEqual(['', '', '', '']);
    // Until the bank's page is there, a second payment cannot be started.
    expect(screen.getByRole('button', { name: text.paying })).toBeDisabled();
  });

  it('says so when the bank’s page cannot be opened, and lets the customer try again', async () => {
    orderApi(order());
    vi.mocked(openBankPage).mockReturnValue(false);
    const sent = paymentApi(() => HttpResponse.json({ threeDsHtml: HTML }));
    renderCheckout(PATH);
    const user = userEvent.setup();
    await fillIn(user);
    await user.click(pay());
    expect(await screen.findByText(text.notStarted)).toBeInTheDocument();
    expect(values()).toEqual(['', '', '', '']);

    await fillIn(user);
    await user.click(pay());
    await waitFor(() => expect(sent).toHaveLength(2));
  });

  // Spec F4 §9: the card lives in the form's memory only.
  it('leaves the card in no cache, store, address or browser storage', async () => {
    orderApi(order());
    const logged = (['log', 'info', 'warn', 'error', 'debug'] as const).map((level) =>
      vi.spyOn(console, level).mockImplementation(() => {}),
    );
    paymentApi(() => problem(422, 'PAYMENT_CARD_REJECTED'));
    const { router, queryClient } = renderCheckout(PATH);
    const user = userEvent.setup();
    await fillIn(user);

    const kept = () =>
      JSON.stringify([
        queryClient
          .getQueryCache()
          .getAll()
          .map(({ queryKey, state }) => [queryKey, state]),
        queryClient
          .getMutationCache()
          .getAll()
          .map(({ state }) => state),
        useAuthStore.getState(),
        useToastStore.getState(),
        router.state.location,
        { ...localStorage },
        { ...sessionStorage },
        logged.flatMap((spy) => spy.mock.calls.map((call) => call.map(String))),
      ]);
    const card = /5528 ?7900 ?0000 ?0008|12 \/ 39|"987"/;
    expect(kept()).not.toMatch(card);
    await user.click(pay());
    expect(await screen.findByText(tr.errors.PAYMENT_CARD_REJECTED)).toBeInTheDocument();
    expect(kept()).not.toMatch(card);
    logged.forEach((spy) => spy.mockRestore());
  });

  it('checks the fields before sending, and says what is wrong', async () => {
    orderApi(order());
    const sent = paymentApi(() => HttpResponse.json({ threeDsHtml: HTML }));
    renderCheckout(PATH);
    const user = userEvent.setup();
    await user.type(await screen.findByRole('textbox', { name: text.number }), '4111111111111111');
    await user.type(field(text.expiry), '0120');
    await user.type(field(text.cvc), '12');
    // A wrong check digit.
    await user.type(field(text.number), '{Backspace}2');
    await user.click(pay());

    await waitFor(() =>
      expect(field(text.number)).toHaveAccessibleDescription(tr.validation.CARD_NUMBER_INVALID),
    );
    expect(field(text.holder)).toHaveAccessibleDescription(tr.validation.NotBlank);
    expect(field(text.expiry)).toHaveAccessibleDescription(tr.validation.CARD_EXPIRED);
    expect(field(text.cvc)).toHaveAccessibleDescription(
      `${text.cvcHint} ${tr.validation.CARD_CVC_INVALID}`,
    );
    expect(sent).toHaveLength(0);
  });

  it('puts the backend’s field errors on the fields and keeps the rest', async () => {
    orderApi(order());
    paymentApi(() =>
      HttpResponse.json(
        {
          status: 400,
          code: 'VALIDATION_FAILED',
          errors: [{ field: 'expireYear', code: 'CARD_EXPIRED' }],
        },
        { status: 400 },
      ),
    );
    renderCheckout(PATH);
    const user = userEvent.setup();
    await fillIn(user);
    await user.click(pay());

    await waitFor(() =>
      expect(field(text.expiry)).toHaveAccessibleDescription(tr.validation.CARD_EXPIRED),
    );
    expect(field(text.holder)).toHaveValue('Deniz Kaya');
  });

  it('clears a refused card and uses a new key for the next try', async () => {
    orderApi(order());
    const sent = paymentApi(() => problem(422, 'PAYMENT_CARD_REJECTED'));
    renderCheckout(PATH);
    const user = userEvent.setup();
    await fillIn(user);
    await user.click(pay());
    expect(await screen.findByText(tr.errors.PAYMENT_CARD_REJECTED)).toBeInTheDocument();
    expect(values()).toEqual(['', '', '', '']);

    await fillIn(user);
    await user.click(pay());
    await waitFor(() => expect(sent).toHaveLength(2));
    expect(sent[1]!.key).not.toBe(sent[0]!.key);
    expect(openBankPage).not.toHaveBeenCalled();
  });

  it('knows the card brand, and what an American Express card looks like', async () => {
    orderApi(order());
    renderCheckout(PATH);
    const user = userEvent.setup();
    await user.type(await screen.findByRole('textbox', { name: text.number }), '374427000000003');

    expect(field(text.number)).toHaveValue('3744 270000 00003');
    expect(screen.getAllByText('American Express')).toHaveLength(2);
    expect(screen.getByText(text.cvcHintAmex)).toBeInTheDocument();
    await user.type(field(text.cvc), '12345');
    expect(field(text.cvc)).toHaveValue('1234');
  });

  it('keeps the caret in place while the number is corrected', async () => {
    orderApi(order());
    renderCheckout(PATH);
    const user = userEvent.setup();
    const number = await screen.findByRole<HTMLInputElement>('textbox', { name: text.number });
    await user.type(number, '552879');
    await user.type(number, '1', { initialSelectionStart: 1, initialSelectionEnd: 1 });

    expect(number).toHaveValue('5152 879');
    expect(number.selectionStart).toBe(2);
  });

  it('says why the last try failed', async () => {
    orderApi(order({ payment: { state: 'AWAITING', lastFailure: 'INSUFFICIENT_FUNDS' } }));
    renderCheckout(PATH);
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(text.failedTitle);
    expect(alert).toHaveTextContent(tr.paymentFailure.INSUFFICIENT_FUNDS);
  });

  it('closes the form when the time is up, also with a request on its way', async () => {
    orderApi(order({ reservedUntil: new Date(Date.now() + 3_000).toISOString() }));
    let answer = () => {};
    const held = new Promise<void>((resolve) => {
      answer = resolve;
    });
    const sent = paymentApi(async () => {
      await held;
      return HttpResponse.json({ threeDsHtml: HTML });
    });
    renderCheckout(PATH);
    const user = userEvent.setup();
    await fillIn(user);
    await user.click(pay());
    await waitFor(() => expect(sent).toHaveLength(1));

    expect(
      await screen.findByRole('heading', { name: tr.checkout.result.expiredTitle }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: tr.checkout.backToCart })).toHaveAttribute(
      'href',
      '/sepet',
    );
    answer();
    await act(() => delay(50));
    expect(openBankPage).not.toHaveBeenCalled();
  });

  it.each<[OrderResponse['payment']['state'], Partial<OrderResponse>]>([
    ['PAID', { status: 'PAID' }],
    ['PROCESSING', {}],
  ])('shows the result of an order that is %s', async (state, overrides) => {
    orderApi(order({ ...overrides, payment: { state } }));
    const { router } = renderCheckout(PATH);
    await waitFor(() => expect(router.state.location.pathname).toBe('/odeme/sonuc'));
    expect(router.state.location.search).toBe(`?siparis=${NUMBER}`);
  });

  it('looks at the order again when it cannot be paid any more', async () => {
    const api = orderApi(order());
    paymentApi(() => {
      api.current = order({ payment: { state: 'PROCESSING' } });
      return problem(409, 'PAYMENT_IN_PROGRESS');
    });
    const { router } = renderCheckout(PATH);
    const user = userEvent.setup();
    await fillIn(user);
    await user.click(pay());
    await waitFor(() => expect(router.state.location.pathname).toBe('/odeme/sonuc'));
  });

  it('cancels the order after asking', async () => {
    orderApi(order());
    let cancelled = 0;
    server.use(
      http.post(`${API}/orders/${NUMBER}/cancel`, () => {
        cancelled++;
        return HttpResponse.json(order({ status: 'CANCELLED', payment: { state: 'CLOSED' } }));
      }),
    );
    renderCheckout(PATH);
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: text.cancel }));
    const dialog = await screen.findByRole('alertdialog', { name: text.cancelTitle });
    expect(cancelled).toBe(0);
    await user.click(within(dialog).getByRole('button', { name: text.cancelConfirm }));
    expect(await screen.findByText('SEPET')).toBeInTheDocument();
    expect(cancelled).toBe(1);
  });

  it('knows no order of somebody else', async () => {
    server.use(http.get(`${API}/orders/:number`, () => problem(404, 'RESOURCE_NOT_FOUND')));
    renderCheckout(PATH);
    expect(await screen.findByText(text.notFound)).toBeInTheDocument();
  });
});
