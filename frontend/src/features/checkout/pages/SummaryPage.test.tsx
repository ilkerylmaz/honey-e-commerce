import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, beforeEach, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { CheckoutRequest } from '@/shared/api/generated/model';
import { API, problem } from '@/test/auth';
import { cartApi, chestnut, V1 } from '@/test/cart';
import { server } from '@/test/server';
import { customerApi, home, NUMBER, order, orderApi, renderCheckout, work } from '../test-utils';

const text = tr.checkout.review;
const PATH = '/odeme/ozet?teslimat=a1&fatura=a2';

type Answer = () => Response | Promise<Response>;
const placed: Answer = () => HttpResponse.json(order(), { status: 201 });

/** Answers the checkouts one after the other; the last answer stays. */
function checkoutApi(...answers: Answer[]) {
  const sent: { key: string | null; body: CheckoutRequest }[] = [];
  server.use(
    http.post(`${API}/checkout`, async ({ request }) => {
      sent.push({
        key: request.headers.get('Idempotency-Key'),
        body: (await request.json()) as CheckoutRequest,
      });
      return answers[Math.min(sent.length, answers.length) - 1]!();
    }),
  );
  return sent;
}

const consents = () => screen.findAllByRole('checkbox');
const confirm = () => screen.getByRole('button', { name: text.confirm });

async function accept(user: ReturnType<typeof userEvent.setup>) {
  for (const consent of await consents()) {
    await user.click(consent);
  }
}

describe('SummaryPage', () => {
  let variants: Parameters<typeof cartApi>[0];
  let customer: ReturnType<typeof customerApi>;

  beforeAll(() => Promise.all([import('./SummaryPage'), import('./CardPage')]), 30_000);
  beforeEach(() => {
    variants = { [V1]: chestnut };
    cartApi(variants, [{ variantId: V1, quantity: 1 }]);
    customer = customerApi([home, work]);
    orderApi(order());
  });

  it('places the order shown and goes on to the card', async () => {
    const sent = checkoutApi(placed);
    const { router } = renderCheckout(PATH);
    const user = userEvent.setup();

    expect(await screen.findByRole('region', { name: text.shipping })).toHaveTextContent('Ev');
    expect(screen.getByRole('region', { name: text.billing })).toHaveTextContent('İş');
    await user.type(screen.getByRole('textbox', { name: text.note }), ' Zil bozuk{Enter}ara ');
    await accept(user);
    await user.dblClick(confirm());

    await waitFor(() => expect(router.state.location.pathname).toBe(`/odeme/kart/${NUMBER}`));
    expect(sent).toHaveLength(1);
    expect(sent[0]!.key).toMatch(/^[0-9a-f-]{36}$/);
    expect(sent[0]!.body).toEqual({
      shippingAddressId: 'a1',
      billingAddressId: 'a2',
      customerNote: 'Zil bozuk ara',
      preInformationAccepted: true,
      distanceSalesAccepted: true,
      expectedTotal: '349.00',
    });
    expect(
      await screen.findByRole('link', { name: tr.checkout.card.backToSummary }),
    ).toHaveAttribute('href', PATH);
  });

  it('asks for both consents, neither given in advance', async () => {
    const sent = checkoutApi(placed);
    renderCheckout(PATH);
    const user = userEvent.setup();

    const [first, second] = await consents();
    expect(first).not.toBeChecked();
    expect(second).not.toBeChecked();
    await user.click(screen.getAllByText('okudum ve onaylıyorum.')[0]!);
    expect(first).toBeChecked();
    await user.click(confirm());

    expect(await screen.findByText(tr.validation.AssertTrue)).toBeInTheDocument();
    expect(second).toHaveAccessibleDescription(tr.validation.AssertTrue);
    expect(sent).toHaveLength(0);
  });

  it('opens the documents filled in with this order, without accepting them', async () => {
    renderCheckout(PATH);
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Ön bilgilendirme formunu' }));
    const dialog = await screen.findByRole('dialog', { name: tr.legal.preInformation.title });
    expect(dialog).toHaveTextContent(tr.legal.draft);
    expect(dialog).toHaveTextContent('Moda Mah. Örnek Sok. No: 12, D: 5');
    expect(dialog).toHaveTextContent('Merkez Mah. Örnek Cad. No: 8, Kat: 2');
    expect(dialog).toHaveTextContent('deniz@example.com');
    expect(dialog).toHaveTextContent('Kestane Balı (450 g) × 1');
    expect(dialog).toHaveTextContent('₺349,00');
    await user.click(within(dialog).getByRole('button', { name: tr.common.close }));
    for (const consent of await consents()) {
      expect(consent).not.toBeChecked();
    }
  });

  it('shows the new total and asks again when it changed', async () => {
    const sent = checkoutApi(() => {
      variants[V1] = { ...chestnut, price: 400 };
      return problem(409, 'CHECKOUT_TOTAL_CHANGED');
    }, placed);
    const { router } = renderCheckout(PATH);
    const user = userEvent.setup();
    await accept(user);
    await user.click(confirm());

    expect(await screen.findByText(tr.errors.CHECKOUT_TOTAL_CHANGED)).toBeInTheDocument();
    expect(await screen.findByText('₺449,00')).toBeInTheDocument();
    for (const consent of await consents()) {
      expect(consent).not.toBeChecked();
    }

    await accept(user);
    await user.click(confirm());
    await waitFor(() => expect(router.state.location.pathname).toBe(`/odeme/kart/${NUMBER}`));
    expect(sent[1]!.body.expectedTotal).toBe('449.00');
    expect(sent[1]!.key).not.toBe(sent[0]!.key);
  });

  it('goes back to the cart when the last product sold out', async () => {
    checkoutApi(() => {
      variants[V1] = { ...chestnut, stock: 0 };
      return problem(409, 'CART_ITEM_OUT_OF_STOCK');
    });
    renderCheckout(PATH);
    const user = userEvent.setup();
    await accept(user);
    await user.click(confirm());
    expect(await screen.findByText('SEPET')).toBeInTheDocument();
  });

  it('repeats an unanswered request with its key, an answered one with a new key', async () => {
    const sent = checkoutApi(
      () => HttpResponse.error(),
      () => problem(500, 'INTERNAL_ERROR'),
      placed,
    );
    const { router } = renderCheckout(PATH);
    const user = userEvent.setup();
    await accept(user);

    await user.click(confirm());
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    await user.click(confirm());
    expect(await screen.findByText(tr.errors.INTERNAL_ERROR)).toBeInTheDocument();
    await user.click(confirm());
    await waitFor(() => expect(router.state.location.pathname).toBe(`/odeme/kart/${NUMBER}`));

    expect(sent).toHaveLength(3);
    expect(sent[1]!.key).toBe(sent[0]!.key);
    expect(sent[2]!.key).not.toBe(sent[0]!.key);
  });

  it('goes back to the addresses when the chosen one is gone', async () => {
    checkoutApi(() => {
      customer.addresses = [work];
      return HttpResponse.json(
        {
          status: 400,
          code: 'VALIDATION_FAILED',
          errors: [{ field: 'shippingAddressId', code: 'ADDRESS_NOT_FOUND' }],
        },
        { status: 400 },
      );
    });
    const { router } = renderCheckout(PATH);
    const user = userEvent.setup();
    await accept(user);
    await user.click(confirm());
    await waitFor(() => expect(router.state.location.pathname).toBe('/odeme/adres'));
  });

  it.each(['/odeme/ozet', '/odeme/ozet?teslimat=baska', '/odeme/ozet?teslimat=a1&fatura=baska'])(
    'asks for the addresses first on %s',
    async (path) => {
      const { router } = renderCheckout(path);
      await waitFor(() => expect(router.state.location.pathname).toBe('/odeme/adres'));
    },
  );

  it('does not let an unverified customer order', async () => {
    customer.emailVerified = false;
    const { router } = renderCheckout(PATH);
    await waitFor(() => expect(router.state.location.pathname).toBe('/odeme/adres'));
  });
});
