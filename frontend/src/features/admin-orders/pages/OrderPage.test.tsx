import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type { AdminOrderResponse, RefundResponse } from '@/shared/api/generated/model';
import { problem } from '@/test/auth';
import { server } from '@/test/server';
import {
  CUSTOMER_ID,
  NUMBER,
  order,
  orderApi,
  ORDER_ID,
  ORDERS_API,
  PAGE,
  payments,
  refund,
  renderAdminOrders,
} from '../test-utils';

const text = trAdmin.adminOrders;
const ONE = `${ORDERS_API}/${NUMBER}`;
const longAgo = '2026-12-16T12:00:00Z';
const shipment = { carrier: 'Yurtiçi', trackingNumber: 'YK1', shippedAt: '2026-12-17T09:00:00Z' };

const loaded = () => screen.findByRole('heading', { level: 1, name: `#${NUMBER}` });
const button = (name: string) => screen.getByRole('button', { name });
const actionButtons = () => {
  const group = screen.queryByRole('group', { name: text.detail.actions });
  return group
    ? within(group)
        .getAllByRole('button')
        .map((item) => item.textContent)
    : [];
};

/** Answers a POST and notes its body. */
function post(path: string, answer: () => Response) {
  const bodies: unknown[] = [];
  server.use(
    http.post(`${ONE}/${path}`, async ({ request }) => {
      const body = await request.text();
      bodies.push(body === '' ? null : JSON.parse(body));
      return answer();
    }),
  );
  return bodies;
}

async function open(initial: AdminOrderResponse, refunds: RefundResponse[] = []) {
  const state = orderApi(initial, refunds);
  const user = userEvent.setup();
  renderAdminOrders(PAGE);
  await loaded();
  await screen.findByRole('heading', { name: text.payments.title });
  return { state, user };
}

describe('OrderPage', () => {
  beforeAll(() => import('./OrderPage'), 30_000);

  it('shows everything about the order', async () => {
    await open(
      order({
        customerNote: 'Zil çalışmıyor.',
        history: [
          ...order().history,
          {
            fromStatus: 'PAID',
            toStatus: 'PREPARING',
            changedAt: '2026-12-16T13:00:00Z',
            changedBy: 'ADMIN',
          },
        ],
      }),
    );

    expect(screen.getByText('deniz@example.com')).toBeInTheDocument();
    expect(screen.getByText('Zil çalışmıyor.')).toBeInTheDocument();
    expect(screen.getByText('Stok kodu: BAL-KST-450')).toBeInTheDocument();
    expect(screen.getByText('22416032')).toBeInTheDocument();
    expect(screen.getByText('Visa •••• 2187')).toBeInTheDocument();
    expect(screen.getByText(new RegExp(`· ${text.history.actor.ADMIN}$`))).toBeInTheDocument();
    expect(screen.getByText(text.legal.PRE_INFO_FORM)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: text.detail.customerOrders })).toHaveAttribute(
      'href',
      `/admin/siparisler?user=${CUSTOMER_ID}`,
    );
    // Only with user:manage.
    expect(screen.queryByRole('link', { name: text.detail.customerPage })).not.toBeInTheDocument();
    // Only with audit:read.
    expect(screen.queryByRole('link', { name: trAdmin.admin.history })).not.toBeInTheDocument();
  });

  it('links to the account for an admin with user:manage', async () => {
    orderApi(order());
    renderAdminOrders(PAGE, ['user:manage']);

    expect(await screen.findByRole('link', { name: text.detail.customerPage })).toHaveAttribute(
      'href',
      `/admin/uyeler/${CUSTOMER_ID}`,
    );
  });

  it('links to what admins did with it, only with audit:read', async () => {
    orderApi(order());
    renderAdminOrders(PAGE, ['audit:read']);

    expect(await screen.findByRole('link', { name: trAdmin.admin.history })).toHaveAttribute(
      'href',
      `/admin/islem-kayitlari?type=ORDER&entity=${ORDER_ID}`,
    );
  });

  it('shows that the customer was banned before the order was paid', async () => {
    await open(
      order({
        status: 'CANCELLED',
        history: [
          ...order().history.slice(0, 1),
          {
            fromStatus: 'PENDING_PAYMENT',
            toStatus: 'CANCELLED',
            changedAt: '2026-12-16T11:40:00Z',
            changedBy: 'ADMIN',
            reason: 'ACCOUNT_BANNED',
          },
        ],
      }),
    );

    expect(screen.getByText(text.history.reason.ACCOUNT_BANNED)).toBeInTheDocument();
  });

  it('shows the order of a deleted account', async () => {
    await open(order({ customer: undefined }));

    expect(screen.getByText(text.detail.customerDeleted)).toBeInTheDocument();
  });

  it.each<[AdminOrderResponse['status'], string[]]>([
    ['PENDING_PAYMENT', []],
    ['PAID', [text.prepare.button, text.cancel.button]],
    ['PREPARING', [text.ship.button, text.cancel.button]],
    ['SHIPPED', [text.deliver.button, text.correctShipment.button]],
    ['DELIVERED', [text.refund.button]],
    ['EXPIRED', []],
    ['CANCELLED', []],
    ['REFUNDED', []],
  ])('offers only what can be done with a %s order', async (status, expected) => {
    await open(order({ status }));

    expect(actionButtons()).toEqual(expected);
  });

  it('asks before a step and shows the new state', async () => {
    const { state, user } = await open(order());
    const bodies = post('preparation', () => {
      state.order = order({ status: 'PREPARING' });
      return HttpResponse.json(state.order);
    });

    await user.click(button(text.prepare.button));
    const dialog = screen.getByRole('alertdialog', { name: text.prepare.title });
    expect(bodies).toHaveLength(0);
    await user.click(within(dialog).getByRole('button', { name: text.prepare.confirm }));

    expect(await screen.findByText(text.prepare.done)).toBeInTheDocument();
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    expect(bodies).toHaveLength(1);
    expect(actionButtons()).toEqual([text.ship.button, text.cancel.button]);
  });

  it('reloads the order if another admin was faster', async () => {
    const { state, user } = await open(order());
    post('preparation', () => {
      state.order = order({ status: 'SHIPPED', shipment });
      return problem(409, 'ORDER_INVALID_TRANSITION');
    });

    await user.click(button(text.prepare.button));
    await user.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: text.prepare.confirm }),
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(
      `${tr.errors.ORDER_INVALID_TRANSITION} ${text.reloaded}`,
    );
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    expect(actionButtons()).toEqual([text.deliver.button, text.correctShipment.button]);
  });

  it('reloads the order if it was cancelled before it could be shipped', async () => {
    const { state, user } = await open(order({ status: 'PREPARING' }));
    post('shipment', () => {
      state.order = order({ status: 'CANCELLED' });
      return problem(409, 'ORDER_INVALID_TRANSITION');
    });

    await user.click(button(text.ship.button));
    await user.click(button(text.ship.confirm));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      `${tr.errors.ORDER_INVALID_TRANSITION} ${text.reloaded}`,
    );
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(actionButtons()).toEqual([]);
  });

  it('reloads the order if it was shipped before it could be cancelled', async () => {
    const { state, user } = await open(order({ status: 'PREPARING' }));
    post('cancellation', () => {
      state.order = order({ status: 'SHIPPED', shipment });
      return problem(409, 'ORDER_INVALID_TRANSITION');
    });

    await user.click(button(text.cancel.button));
    await user.type(screen.getByLabelText(text.refund.reason), 'Müşteri vazgeçti');
    await user.click(button(text.cancel.confirm));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      `${tr.errors.ORDER_INVALID_TRANSITION} ${text.reloaded}`,
    );
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(actionButtons()).toEqual([text.deliver.button, text.correctShipment.button]);
  });

  it('keeps the dialog open if a step failed for another reason', async () => {
    const { user } = await open(order({ status: 'SHIPPED', shipment }));
    post('delivery', () => problem(500, 'INTERNAL_ERROR'));

    await user.click(button(text.deliver.button));
    const dialog = screen.getByRole('alertdialog');
    await user.click(within(dialog).getByRole('button', { name: text.deliver.confirm }));

    expect(await within(dialog).findByRole('alert')).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: text.deliver.confirm })).toBeEnabled();
  });

  it('ships with the carrier and the tracking number', async () => {
    const { state, user } = await open(order({ status: 'PREPARING' }));
    const bodies = post('shipment', () => {
      state.order = order({ status: 'SHIPPED', shipment });
      return HttpResponse.json(state.order);
    });

    await user.click(button(text.ship.button));
    const carrier = screen.getByLabelText(text.ship.carrier);
    await user.click(carrier);
    await user.paste('k'.repeat(61));
    await user.click(
      within(screen.getByRole('dialog')).getByRole('button', { name: text.ship.confirm }),
    );
    expect(await screen.findByText(tr.validation.Size)).toBeInTheDocument();
    expect(bodies).toHaveLength(0);

    await user.clear(carrier);
    await user.type(carrier, ' Yurtiçi ');
    await user.type(screen.getByLabelText(text.ship.trackingNumber), 'YK1');
    await user.click(
      within(screen.getByRole('dialog')).getByRole('button', { name: text.ship.confirm }),
    );

    expect(await screen.findByText(text.ship.done)).toBeInTheDocument();
    expect(bodies).toEqual([{ carrier: 'Yurtiçi', trackingNumber: 'YK1' }]);
    expect(screen.getByText('YK1')).toBeInTheDocument();
  });

  it('corrects the shipment, starting from what is there', async () => {
    const { user } = await open(order({ status: 'SHIPPED', shipment }));
    let body: unknown;
    server.use(
      http.put(`${ONE}/shipment`, async ({ request }) => {
        body = await request.json();
        return HttpResponse.json(order({ status: 'SHIPPED', shipment }));
      }),
    );

    await user.click(button(text.correctShipment.button));
    const number = screen.getByLabelText(text.ship.trackingNumber);
    expect(number).toHaveValue('YK1');
    await user.type(number, '23');
    await user.click(button(text.correctShipment.confirm));

    expect(await screen.findByText(text.correctShipment.done)).toBeInTheDocument();
    expect(body).toEqual({ carrier: 'Yurtiçi', trackingNumber: 'YK123' });
  });

  it('cancels a paid order once there is a reason', async () => {
    const { state, user } = await open(order());
    const bodies = post('cancellation', () => {
      const done = refund();
      state.order = order({ status: 'CANCELLED', refundedAt: longAgo });
      state.payments = payments([done]);
      return HttpResponse.json(done);
    });

    await user.click(button(text.cancel.button));
    const dialog = screen.getByRole('dialog', { name: text.cancel.title });
    expect(dialog).toHaveTextContent('Bu işlem geri alınamaz.');
    expect(dialog).toHaveTextContent('₺767,00');
    expect(dialog).toHaveTextContent('Visa •••• 2187');
    expect(within(dialog).queryByRole('checkbox')).not.toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: text.cancel.confirm }));
    expect(await within(dialog).findByText(tr.validation.NotBlank)).toBeInTheDocument();
    expect(bodies).toHaveLength(0);

    await user.type(within(dialog).getByLabelText(text.refund.reason), 'Müşteri vazgeçti');
    await user.click(within(dialog).getByRole('button', { name: text.cancel.confirm }));

    expect(
      await screen.findByText('Sipariş iptal edildi. İade edilen: ₺767,00 (Visa •••• 2187).'),
    ).toBeInTheDocument();
    expect(bodies).toEqual([{ reason: 'Müşteri vazgeçti' }]);
    expect(actionButtons()).toEqual([]);
    expect(screen.getByText(/1\. işlem, iptal/)).toHaveTextContent(text.refund.status.SUCCEEDED);
  });

  it('takes a delivered order back, into stock only if the admin says so', async () => {
    const { user } = await open(order({ status: 'DELIVERED', shipment }));
    const bodies = post('refund', () => HttpResponse.json(refund({ purpose: 'RETURN' })));

    await user.click(button(text.refund.button));
    const dialog = screen.getByRole('dialog', { name: text.refund.title });
    expect(dialog).toHaveTextContent('Bu işlem geri alınamaz.');
    expect(dialog).toHaveTextContent('₺767,00');
    expect(dialog).toHaveTextContent('Visa •••• 2187');
    expect(screen.getByRole('checkbox', { name: text.refund.restock })).not.toBeChecked();
    await user.type(screen.getByLabelText(text.refund.reason), 'Kavanoz kırık');
    await user.click(button(text.refund.confirm));

    expect(await screen.findByText(/^Sipariş iade edildi\./)).toBeInTheDocument();
    expect(bodies).toEqual([{ reason: 'Kavanoz kırık', restock: false }]);

    await user.click(button(text.refund.button));
    await user.type(screen.getByLabelText(text.refund.reason), 'Yanlış ürün');
    await user.click(screen.getByRole('checkbox', { name: text.refund.restock }));
    await user.click(button(text.refund.confirm));
    await waitFor(() => expect(bodies).toHaveLength(2));
    expect(bodies[1]).toEqual({ reason: 'Yanlış ürün', restock: true });
  });

  it('says why the bank refused, and lets the order go on', async () => {
    const { state, user } = await open(order());
    post('cancellation', () => {
      const failed = refund({ status: 'FAILED', failureCode: 'TRY_TOMORROW' });
      state.payments = payments([failed]);
      return HttpResponse.json(failed);
    });

    await user.click(button(text.cancel.button));
    await user.type(screen.getByLabelText(text.refund.reason), 'Müşteri vazgeçti');
    await user.click(button(text.cancel.confirm));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      `Para iade edilmedi. ${text.refund.failure.TRY_TOMORROW}`,
    );
    expect(actionButtons()).toEqual([text.prepare.button, text.cancel.button]);
  });

  it('never says "try again" if nobody knows whether the refund started', async () => {
    const { state, user } = await open(order());
    post('cancellation', () => {
      state.order = order({ refundOpen: true });
      state.payments = payments([
        refund({ status: 'PENDING', lastRequestAt: new Date().toISOString() }),
      ]);
      return HttpResponse.error();
    });

    await user.click(button(text.cancel.button));
    await user.type(screen.getByLabelText(text.refund.reason), 'Müşteri vazgeçti');
    await user.click(button(text.cancel.confirm));

    expect(await screen.findByText(text.refund.noAnswer)).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: text.openRefund.title })).toBeInTheDocument();
    expect(actionButtons()).toEqual([]);
  });

  describe('with an open refund', () => {
    const pending = (overrides: Partial<RefundResponse> = {}) =>
      refund({
        status: 'PENDING',
        providerErrorCode: '8514',
        lastRequestAt: longAgo,
        ...overrides,
      });

    it('blocks the order and asks for a look at the provider', async () => {
      await open(order({ refundOpen: true }), [pending()]);

      const alert = screen.getByRole('region', { name: text.openRefund.title });
      expect(alert).toHaveTextContent('22416032');
      expect(alert).toHaveTextContent('8514');
      expect(actionButtons()).toEqual([]);
      for (const choice of ['retry', 'REFUNDED', 'NOT_REFUNDED'] as const) {
        expect(button(text.openRefund[choice].button)).toBeEnabled();
      }
    });

    it('waits a minute after the last request', async () => {
      await open(order({ refundOpen: true }), [
        pending({ lastRequestAt: new Date(Date.now() - 20_000).toISOString() }),
      ]);

      for (const choice of ['retry', 'REFUNDED', 'NOT_REFUNDED'] as const) {
        expect(button(text.openRefund[choice].button)).toBeDisabled();
      }
      expect(screen.getByText(/(40|39) saniye kaldı/)).toBeInTheDocument();
    });

    it('can not be marked "not refunded" once a part went back', async () => {
      await open(order({ refundOpen: true }), [
        pending({
          method: 'REFUND',
          items: [
            {
              orderItemId: 'item-1',
              amount: '718.00',
              status: 'SUCCEEDED',
              providerTransactionId: '24',
            },
            { amount: '49.00', status: 'UNCLEAR', providerTransactionId: '25' },
          ],
        }),
      ]);

      expect(screen.getByText('2 kalemden 1 tanesinin parası iade edildi.')).toBeInTheDocument();
      expect(
        screen.queryByRole('button', { name: text.openRefund.NOT_REFUNDED.button }),
      ).not.toBeInTheDocument();
      const items = within(screen.getByRole('list', { name: text.refund.items }));
      const [product, shipping] = items.getAllByRole('listitem');
      expect(product).toHaveTextContent('Kestane Balı');
      expect(shipping).toHaveTextContent(text.refund.shipping);
    });

    it('asks the provider again', async () => {
      const { state, user } = await open(order({ refundOpen: true }), [pending()]);
      const bodies = post('refund/retry', () => {
        state.order = order({ status: 'CANCELLED' });
        state.payments = payments([refund()]);
        return HttpResponse.json(refund());
      });

      await user.click(button(text.openRefund.retry.button));
      await user.click(
        within(screen.getByRole('alertdialog')).getByRole('button', {
          name: text.openRefund.retry.button,
        }),
      );

      expect(await screen.findByText(/^Sipariş iptal edildi\./)).toBeInTheDocument();
      expect(bodies).toHaveLength(1);
      expect(
        screen.queryByRole('heading', { name: text.openRefund.title }),
      ).not.toBeInTheDocument();
    });

    it.each([
      ['REFUNDED', /^Sipariş iptal edildi\./],
      ['NOT_REFUNDED', text.openRefund.NOT_REFUNDED.done],
    ] as const)('marks it as %s', async (outcome, message) => {
      const { user } = await open(order({ refundOpen: true }), [pending()]);
      const bodies = post('refund/resolution', () =>
        HttpResponse.json(
          outcome === 'REFUNDED'
            ? refund()
            : refund({ status: 'FAILED', failureCode: 'MARKED_NOT_REFUNDED' }),
        ),
      );

      await user.click(button(text.openRefund[outcome].button));
      const dialog = screen.getByRole('alertdialog', { name: text.openRefund[outcome].title });
      await user.click(
        within(dialog).getByRole('button', { name: text.openRefund[outcome].button }),
      );

      expect(await screen.findByText(message)).toBeInTheDocument();
      expect(bodies).toEqual([{ outcome }]);
    });

    it('reloads if another admin has closed it', async () => {
      const { state, user } = await open(order({ refundOpen: true }), [pending()]);
      post('refund/retry', () => {
        state.order = order({ status: 'CANCELLED' });
        state.payments = payments([refund()]);
        return problem(409, 'REFUND_NOT_OPEN');
      });

      await user.click(button(text.openRefund.retry.button));
      await user.click(
        within(screen.getByRole('alertdialog')).getByRole('button', {
          name: text.openRefund.retry.button,
        }),
      );

      expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.REFUND_NOT_OPEN);
      await waitFor(() =>
        expect(
          screen.queryByRole('heading', { name: text.openRefund.title }),
        ).not.toBeInTheDocument(),
      );
    });
  });

  it('says that there is no such order', async () => {
    server.use(http.get(ONE, () => problem(404, 'RESOURCE_NOT_FOUND')));
    renderAdminOrders(PAGE);

    expect(
      await screen.findByRole('heading', { name: text.detail.notFoundTitle }),
    ).toBeInTheDocument();
  });

  it('shows the order even if its payments can not be loaded', async () => {
    orderApi(order());
    server.use(http.get(`${ONE}/payments`, () => problem(403, 'ACCESS_DENIED')));
    renderAdminOrders(PAGE);

    await loaded();
    expect(await screen.findByText(text.payments.loadFailed)).toBeInTheDocument();
    expect(screen.getByText('deniz@example.com')).toBeInTheDocument();
    expect(screen.queryByText(text.openRefund.notLoaded)).not.toBeInTheDocument();
  });

  it('says that a refund is open even if the payments can not be loaded', async () => {
    orderApi(order({ refundOpen: true }));
    server.use(http.get(`${ONE}/payments`, () => problem(403, 'ACCESS_DENIED')));
    renderAdminOrders(PAGE);

    await loaded();
    expect(await screen.findByText(text.openRefund.notLoaded)).toBeInTheDocument();
    expect(actionButtons()).toEqual([]);
  });
});
