import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { CartItemRequest } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { GUEST_CART_KEY, useGuestCartStore } from '@/shared/cart/guest-cart-store';
import { API, problem } from '@/test/auth';
import { cartApi, chestnut, pine, V1, V2 } from '@/test/cart';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { cartRoutes } from '../routes';

const render = () => renderRoutes([{ path: '/', children: cartRoutes }], '/sepet');

function asGuest(items: CartItemRequest[]) {
  useAuthStore.getState().clear();
  useGuestCartStore.getState().replaceItems(items);
}
const asCustomer = () => useAuthStore.getState().setToken('token');

const line = async (name: string) =>
  (await screen.findByRole('link', { name })).closest<HTMLElement>('li')!;
const summary = () => screen.findByRole('region', { name: tr.cart.summary.title });
const amountOf = (region: HTMLElement, label: string) =>
  within(region).getByText(label).nextElementSibling?.textContent;

describe('CartPage', () => {
  beforeAll(() => import('./CartPage'), 30_000);

  // Criteria 2 and 22.
  it('shows a guest the calculated cart and the way to sign in', async () => {
    cartApi({ [V1]: chestnut, [V2]: pine });
    asGuest([
      { variantId: V1, quantity: 2 },
      { variantId: V2, quantity: 1 },
    ]);
    render();

    const first = await line('Kestane Balı');
    expect(within(first).getByText('Zonguldak · 450 g')).toBeInTheDocument();
    expect(within(first).getByText('₺600,00')).toBeInTheDocument();
    expect(screen.getByText('Sepetindeki ürünler (2)')).toBeInTheDocument();
    const box = await summary();
    expect(amountOf(box, tr.cart.summary.subtotal)).toBe('₺800,00');
    expect(amountOf(box, tr.cart.summary.shipping)).toBe(tr.cart.summary.shippingFree);
    expect(amountOf(box, tr.cart.summary.total)).toBe('₺800,00');
    expect(within(box).getByText(tr.cart.freeShipping.reached)).toBeInTheDocument();
    expect(within(box).getByRole('link', { name: tr.cart.signInToContinue })).toHaveAttribute(
      'href',
      '/giris?next=%2Fsepet',
    );
    expect(localStorage.getItem(GUEST_CART_KEY)).not.toMatch(/price|Kestane/i);
  });

  it('shows a customer the stored cart and the way to the checkout', async () => {
    const api = cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    asCustomer();
    render();

    const box = await summary();
    expect(amountOf(box, tr.cart.summary.shipping)).toBe('₺49,00');
    expect(within(box).getByText('Ücretsiz kargoya ₺450,00 kaldı.')).toBeInTheDocument();
    expect(within(box).getByRole('link', { name: tr.cart.checkout })).toHaveAttribute(
      'href',
      '/odeme/adres',
    );
    expect(api.calls).toEqual(['GET /cart']);
  });

  it('has no way to the checkout with only sold-out lines', async () => {
    cartApi({ [V1]: { ...chestnut, stock: 0 } }, [{ variantId: V1, quantity: 1 }]);
    asCustomer();
    render();

    expect(within(await summary()).getByRole('button', { name: tr.cart.checkout })).toBeDisabled();
  });

  it('sends quick presses as one change and updates the totals', async () => {
    const api = cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    asCustomer();
    render();
    const user = userEvent.setup();

    const increase = within(await line('Kestane Balı')).getByRole('button', {
      name: tr.cart.quantity.increase,
    });
    await user.click(increase);
    await user.click(increase);

    await waitFor(() => expect(screen.getAllByText('₺900,00').length).toBeGreaterThan(1));
    expect(api.calls).toEqual(['GET /cart', `PUT /cart/items/${V1}`]);
    expect(api.bodies.at(-1)).toEqual({ quantity: 3 });
  });

  it('puts a guest’s changed quantity into the browser', async () => {
    cartApi({ [V1]: chestnut });
    asGuest([{ variantId: V1, quantity: 2 }]);
    render();

    await userEvent
      .setup()
      .click(
        within(await line('Kestane Balı')).getByRole('button', { name: tr.cart.quantity.decrease }),
      );

    await waitFor(() =>
      expect(useGuestCartStore.getState().items).toEqual([{ variantId: V1, quantity: 1 }]),
    );
  });

  it('goes back to the real quantity when a change fails, and says why', async () => {
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    server.use(http.put(`${API}/cart/items/:id`, () => problem(500, 'INTERNAL_ERROR')));
    asCustomer();
    render();
    const item = await line('Kestane Balı');

    await userEvent
      .setup()
      .click(within(item).getByRole('button', { name: tr.cart.quantity.increase }));
    const group = within(item).getByRole('group');
    expect(group).toHaveTextContent('2');

    expect(await within(item).findByRole('alert')).toBeInTheDocument();
    await waitFor(() => expect(group).toHaveTextContent('1'));
  });

  it('removes lines until the cart is empty', async () => {
    cartApi({ [V1]: chestnut, [V2]: pine });
    asGuest([
      { variantId: V1, quantity: 1 },
      { variantId: V2, quantity: 1 },
    ]);
    render();
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: 'Kaldır: Kestane Balı' }));
    await waitFor(() => expect(screen.queryByText('Kestane Balı')).not.toBeInTheDocument());
    expect(screen.getByRole('heading', { level: 1 })).toHaveFocus();

    await user.click(screen.getByRole('button', { name: 'Kaldır: Çam Balı' }));
    expect(await screen.findByText(tr.cart.empty.title)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: tr.cart.empty.action })).toHaveAttribute('href', '/');
    expect(useGuestCartStore.getState().items).toEqual([]);
  });

  // Criterion 6.
  it('keeps a sold-out line that can only be removed', async () => {
    cartApi({ [V1]: { ...chestnut, stock: 0 }, [V2]: pine });
    asGuest([
      { variantId: V1, quantity: 2 },
      { variantId: V2, quantity: 1 },
    ]);
    render();

    const item = await line('Kestane Balı');
    expect(within(item).getByText(tr.product.stockStatus.OUT_OF_STOCK)).toBeInTheDocument();
    expect(within(item).getByText('₺0,00')).toBeInTheDocument();
    expect(within(item).getByRole('button', { name: tr.cart.quantity.increase })).toBeDisabled();
    expect(within(item).getByRole('button', { name: /Kaldır/ })).toBeEnabled();
    expect(amountOf(await summary(), tr.cart.summary.subtotal)).toBe('₺200,00');
    expect(screen.queryByText(tr.cart.notices.title)).not.toBeInTheDocument();
  });

  // Criteria 5 and 7.
  it('reports corrections and keeps them in the browser', async () => {
    cartApi({ [V1]: { ...chestnut, stock: 3 }, [V2]: { ...pine, sellable: false } });
    asGuest([
      { variantId: V1, quantity: 5 },
      { variantId: V2, quantity: 1 },
    ]);
    render();

    const notices = (await screen.findByText(tr.cart.notices.title)).closest('[role=status]')!;
    expect(notices).toHaveTextContent('Kestane Balı: en fazla 3 adet');
    expect(notices).toHaveTextContent('Çam Balı artık satışta değil');
    expect(useGuestCartStore.getState().items).toEqual([{ variantId: V1, quantity: 3 }]);
    expect(screen.queryByRole('link', { name: 'Çam Balı' })).not.toBeInTheDocument();
  });

  it('offers a retry when the cart cannot be calculated', async () => {
    cartApi({ [V1]: chestnut });
    let failures = 1;
    server.use(
      http.post(`${API}/cart/preview`, () =>
        failures-- > 0 ? problem(429, 'RATE_LIMITED') : undefined,
      ),
    );
    asGuest([{ variantId: V1, quantity: 1 }]);
    render();

    expect(await screen.findByText(tr.cart.loadFailed)).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: tr.common.retry }));
    expect(await line('Kestane Balı')).toBeInTheDocument();
  });
});
