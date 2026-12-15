import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { ProductSummaryResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { useCartUiStore } from '@/shared/cart/cart-ui-store';
import { useGuestCartStore } from '@/shared/cart/guest-cart-store';
import { useToastStore } from '@/shared/ui/toast-store';
import { cartApi, chestnut, V1 } from '@/test/cart';
import { renderRoutes } from '@/test/render';
import { ProductCard } from './ProductCard';

const product: ProductSummaryResponse = {
  id: 'p1',
  slug: 'kestane-bali',
  name: 'Kestane Balı',
  productType: 'HONEY',
  category: { slug: 'bal', name: 'Bal' },
  priceFrom: '300.00',
  hasMultipleVariants: false,
  singleVariantId: V1,
  stockStatus: 'IN_STOCK',
  isFeatured: false,
};
const render = (overrides: Partial<ProductSummaryResponse> = {}) =>
  renderRoutes(
    [
      { path: '/', element: <ProductCard product={{ ...product, ...overrides }} /> },
      { path: '/urun/:slug', element: <p>detail</p> },
    ],
    '/',
  );
const addButton = { name: `${tr.cart.add}: Kestane Balı` };

// Spec F3 §10, criterion 23.
describe('ProductCard action', () => {
  beforeEach(() => useAuthStore.getState().clear());

  it('adds the only variant and opens the drawer, without leaving the page', async () => {
    cartApi({ [V1]: chestnut });
    const { router } = render();

    await userEvent.setup().click(screen.getByRole('button', addButton));

    await waitFor(() => expect(useCartUiStore.getState().drawerOpen).toBe(true));
    expect(useGuestCartStore.getState().items).toEqual([{ variantId: V1, quantity: 1 }]);
    expect(router.state.location.pathname).toBe('/');
  });

  it('tells in a toast why the product was not added', async () => {
    cartApi({ [V1]: { ...chestnut, stock: 0 } });
    render();

    await userEvent.setup().click(screen.getByRole('button', addButton));

    await waitFor(() =>
      expect(useToastStore.getState().toasts).toMatchObject([
        { tone: 'error', title: tr.errors.CART_ITEM_OUT_OF_STOCK },
      ]),
    );
    expect(useCartUiStore.getState().drawerOpen).toBe(false);
  });

  it('sends the customer to the options of a product with several variants', async () => {
    const { router } = render({ hasMultipleVariants: true, singleVariantId: undefined });

    expect(screen.getByText(tr.product.card.seeOptions)).toBeInTheDocument();
    expect(screen.queryByRole('button', addButton)).not.toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('link', { name: 'Kestane Balı' }));
    expect(router.state.location.pathname).toBe('/urun/kestane-bali');
  });

  it('offers nothing to add for a sold-out product', () => {
    render({ stockStatus: 'OUT_OF_STOCK' });
    expect(screen.queryByRole('button', addButton)).not.toBeInTheDocument();
  });
});
