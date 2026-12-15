import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { useAuthStore } from '@/shared/auth/auth-store';
import { useCartUiStore } from '@/shared/cart/cart-ui-store';
import { useGuestCartStore } from '@/shared/cart/guest-cart-store';
import { cartApi, chestnut, V1 } from '@/test/cart';
import { renderWithProviders } from '@/test/render';
import { PurchaseControls } from './PurchaseControls';

const addToCart = () => screen.getByRole('button', { name: tr.cart.add });
const increase = () => screen.getByRole('button', { name: tr.cart.quantity.increase });
const decrease = () => screen.getByRole('button', { name: tr.cart.quantity.decrease });
const quantity = () => screen.getByRole('group', { name: tr.cart.quantity.label }).textContent;

describe('PurchaseControls', () => {
  beforeEach(() => useAuthStore.getState().clear());

  // Spec F3 §10, criterion 1.
  it('adds the chosen quantity and opens the drawer', async () => {
    const api = cartApi({ [V1]: chestnut });
    const user = userEvent.setup();
    renderWithProviders(<PurchaseControls variantId={V1} soldOut={false} />);

    await user.click(increase());
    expect(quantity()).toBe('2');
    await user.click(addToCart());

    await waitFor(() => expect(useCartUiStore.getState().drawerOpen).toBe(true));
    expect(api.calls).toEqual(['POST /cart/preview']);
    expect(useGuestCartStore.getState().items).toEqual([{ variantId: V1, quantity: 2 }]);
    expect(quantity()).toBe('1');
  });

  it('counts from 1 to 10', async () => {
    const user = userEvent.setup();
    renderWithProviders(<PurchaseControls variantId={V1} soldOut={false} />);

    await user.click(decrease());
    expect(quantity()).toBe('1');
    for (let i = 0; i < 12; i++) {
      await user.click(increase());
    }
    expect(quantity()).toBe('10');
    expect(increase()).toHaveAttribute('aria-disabled', 'true');
    expect(increase()).toHaveFocus();
  });

  it('never adds a sold-out variant', () => {
    renderWithProviders(<PurchaseControls variantId={V1} soldOut />);

    expect(addToCart()).toBeDisabled();
    expect(addToCart()).toHaveAccessibleDescription(tr.catalog.product.soldOutNote);
    expect(increase()).toBeDisabled();
  });

  it('says why an addition was refused, and keeps the drawer closed', async () => {
    cartApi({ [V1]: { ...chestnut, stock: 0 } });
    renderWithProviders(<PurchaseControls variantId={V1} soldOut={false} />);

    await userEvent.setup().click(addToCart());

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.CART_ITEM_OUT_OF_STOCK);
    expect(useCartUiStore.getState().drawerOpen).toBe(false);
    expect(useGuestCartStore.getState().items).toEqual([]);
  });
});
