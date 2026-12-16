import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { AddressRequest } from '@/shared/api/generated/model';
import { API, problem } from '@/test/auth';
import { cartApi, chestnut, pine, V1, V2 } from '@/test/cart';
import { server } from '@/test/server';
import { customerApi, home, renderCheckout, work } from '../test-utils';

const text = tr.checkout.address;
const next = () => screen.findByRole('link', { name: text.continue });
const shipping = () => screen.findByRole('group', { name: text.heading });

describe('AddressPage', () => {
  beforeAll(() => import('./AddressPage'), 30_000);

  it('starts with the default address, for the invoice too', async () => {
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    customerApi([work, home]);
    renderCheckout('/odeme/adres');

    expect(within(await shipping()).getByRole('radio', { name: /^Ev/ })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: text.billingSame })).toBeChecked();
    expect(await next()).toHaveAttribute('href', '/odeme/ozet?teslimat=a1');
    expect(screen.getByText('₺349,00')).toBeInTheDocument();
  });

  it('keeps the chosen addresses in the address bar', async () => {
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    customerApi([home, work]);
    const { router } = renderCheckout('/odeme/adres');
    const user = userEvent.setup();

    await user.click(within(await shipping()).getByRole('radio', { name: 'İş' }));
    expect(router.state.location.search).toBe('?teslimat=a2');

    await user.click(screen.getByRole('checkbox', { name: text.billingSame }));
    const billing = screen.getByRole('group', { name: text.billingHeading });
    expect(within(billing).getByRole('radio', { name: 'İş' })).toBeChecked();
    await user.click(within(billing).getByRole('radio', { name: /^Ev/ }));
    expect(await next()).toHaveAttribute('href', '/odeme/ozet?teslimat=a2&fatura=a1');

    await user.click(screen.getByRole('checkbox', { name: text.billingSame }));
    expect(screen.queryByRole('group', { name: text.billingHeading })).not.toBeInTheDocument();
    expect(await next()).toHaveAttribute('href', '/odeme/ozet?teslimat=a2');
  });

  it('goes back to the cart when there is nothing to order', async () => {
    cartApi({ [V1]: { ...chestnut, stock: 0 } }, [{ variantId: V1, quantity: 1 }]);
    customerApi([home]);
    renderCheckout('/odeme/adres');
    expect(await screen.findByText('SEPET')).toBeInTheDocument();
  });

  it('leaves sold-out lines out of the summary', async () => {
    cartApi({ [V1]: chestnut, [V2]: { ...pine, stock: 0 } }, [
      { variantId: V1, quantity: 1 },
      { variantId: V2, quantity: 1 },
    ]);
    customerApi([home]);
    renderCheckout('/odeme/adres');

    expect(await screen.findByRole('link', { name: 'Kestane Balı' })).toBeInTheDocument();
    expect(screen.queryByText('Çam Balı')).not.toBeInTheDocument();
  });

  it('opens the form without any address and goes on with the saved one', async () => {
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    const customer = customerApi([]);
    let sent: AddressRequest | undefined;
    server.use(
      http.get(`${API}/locations/cities`, () => HttpResponse.json([{ id: 34, name: 'İstanbul' }])),
      http.get(`${API}/locations/cities/34/districts`, () =>
        HttpResponse.json([{ id: 3401, name: 'Kadıköy' }]),
      ),
      http.post(`${API}/me/addresses`, async ({ request }) => {
        sent = (await request.json()) as AddressRequest;
        customer.addresses = [home];
        return HttpResponse.json(home, { status: 201 });
      }),
    );
    renderCheckout('/odeme/adres');
    const user = userEvent.setup();
    const form = tr.account.addresses.form;

    expect(await screen.findByText(text.empty)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: text.continue })).toBeDisabled();
    await user.type(screen.getByLabelText(form.title), 'Ev');
    await user.type(screen.getByLabelText(form.fullName), 'Deniz Kaya');
    await user.type(screen.getByLabelText(form.phone), '5321234567');
    await screen.findByRole('option', { name: 'İstanbul' });
    await user.selectOptions(screen.getByLabelText(form.city), '34');
    await screen.findByRole('option', { name: 'Kadıköy' });
    await user.selectOptions(screen.getByLabelText(form.district), '3401');
    await user.type(screen.getByLabelText(form.addressLine), 'Moda Mah. No: 12');
    await user.click(screen.getByRole('button', { name: text.save }));

    expect(await next()).toHaveAttribute('href', '/odeme/ozet?teslimat=a1');
    expect(sent).toMatchObject({ title: 'Ev', districtId: 3401 });
    expect(screen.queryByRole('button', { name: text.save })).not.toBeInTheDocument();
  });

  it('holds an unverified customer until the address is verified in another tab', async () => {
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    const customer = customerApi([home], false);
    let mails = 0;
    server.use(
      http.post(`${API}/auth/resend-verification`, () => {
        mails++;
        return new HttpResponse(null, { status: 202 });
      }),
    );
    renderCheckout('/odeme/adres');

    expect(
      await screen.findByRole('heading', { name: tr.checkout.unverified.title }),
    ).toBeInTheDocument();
    const blocked = await screen.findByRole('button', { name: text.continue });
    expect(blocked).toBeDisabled();
    expect(blocked).toHaveAccessibleDescription(/deniz@example\.com/);
    await userEvent
      .setup()
      .click(screen.getByRole('button', { name: tr.checkout.unverified.resend }));
    await waitFor(() => expect(mails).toBe(1));

    customer.emailVerified = true;
    fireEvent(document, new Event('visibilitychange', { bubbles: true }));
    expect(await next()).toBeInTheDocument();
    expect(screen.queryByText(tr.checkout.unverified.title)).not.toBeInTheDocument();
  });

  it('says when the addresses cannot be loaded, and tries again', async () => {
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    customerApi([home]);
    server.use(
      http.get(`${API}/me/addresses`, () => problem(400, 'INTERNAL_ERROR'), { once: true }),
    );
    renderCheckout('/odeme/adres');

    expect(await screen.findByText(text.loadFailed)).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: tr.common.retry }));
    expect(await shipping()).toBeInTheDocument();
  });
});
