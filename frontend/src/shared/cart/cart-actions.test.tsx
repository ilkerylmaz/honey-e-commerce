import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import type { ReactNode } from 'react';
import { describe, expect, it } from 'vitest';
import { ApiError } from '@/shared/api/api-error';
import { getGetCartQueryKey } from '@/shared/api/generated/endpoints/cart/cart';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API, guestHandlers } from '@/test/auth';
import { cartApi, chestnut, V1, V2 } from '@/test/cart';
import { server } from '@/test/server';
import { useAddToCart, useUpdateCartItem } from './cart-actions';
import { useCartUiStore } from './cart-ui-store';
import { useGuestCartStore } from './guest-cart-store';

function setup() {
  const queryClient = new QueryClient();
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => ({ add: useAddToCart(), update: useUpdateCartItem() }), {
    wrapper,
  });
  return {
    queryClient,
    add: (variantId: string, quantity: number) =>
      act(() => result.current.add.mutateAsync({ variantId, quantity })),
    addTogether: (variantIds: string[]) =>
      act(() =>
        Promise.all(
          variantIds.map((variantId) => result.current.add.mutateAsync({ variantId, quantity: 1 })),
        ),
      ),
    update: (variantId: string, quantity: number) =>
      act(() => result.current.update.mutateAsync({ variantId, quantity })),
  };
}
const items = () => useGuestCartStore.getState().items;
const uuid = (n: number) => `20000000-0000-4000-8000-${String(n).padStart(12, '0')}`;

describe('cart actions of a guest', () => {
  // Criterion 4.
  it('adds up to ten pieces and reports the cut', async () => {
    cartApi({ [V1]: chestnut });
    useAuthStore.getState().clear();
    const { add } = setup();

    await add(V1, 8);
    await add(V1, 5);

    expect(items()).toEqual([{ variantId: V1, quantity: 10 }]);
    expect(useCartUiStore.getState().notices).toEqual([
      { code: 'QUANTITY_REDUCED', variantId: V1, productName: 'Kestane Balı', quantity: 10 },
    ]);
  });

  // Criterion 8.
  it('refuses a 31st product but still grows the others', async () => {
    const ids = Array.from({ length: 31 }, (_, n) => uuid(n));
    const api = cartApi(Object.fromEntries(ids.map((id) => [id, chestnut])));
    useAuthStore.getState().clear();
    useGuestCartStore
      .getState()
      .replaceItems(ids.slice(0, 30).map((variantId) => ({ variantId, quantity: 1 })));
    const { add } = setup();

    await expect(add(ids[30]!, 1)).rejects.toMatchObject({ code: 'CART_LINE_LIMIT_REACHED' });
    expect(api.calls).toEqual([]);
    await add(ids[0]!, 1);
    expect(items()).toHaveLength(30);
    expect(items()[0]).toEqual({ variantId: ids[0], quantity: 2 });
  });

  it.each([
    ['CART_ITEM_OUT_OF_STOCK', { ...chestnut, stock: 0 }],
    ['CART_ITEM_UNAVAILABLE', { ...chestnut, sellable: false }],
  ])('refuses with %s like the account’s cart, and changes nothing', async (code, variant) => {
    cartApi({ [V1]: variant, [V2]: chestnut });
    useAuthStore.getState().clear();
    useGuestCartStore.getState().replaceItems([{ variantId: V2, quantity: 1 }]);
    const { add } = setup();

    await expect(add(V1, 1)).rejects.toMatchObject({ status: 409, code });
    expect(items()).toEqual([{ variantId: V2, quantity: 1 }]);
  });

  it('adds both of two additions at once', async () => {
    cartApi({ [V1]: chestnut, [V2]: chestnut });
    useAuthStore.getState().clear();
    const { addTogether } = setup();

    await addTogether([V1, V2]);

    expect(items()).toHaveLength(2);
  });
});

describe('cart actions and the session', () => {
  it('changes the account’s cart when signed in, and nothing in the browser', async () => {
    const api = cartApi({ [V1]: chestnut });
    useAuthStore.getState().setToken('token');
    const { add, queryClient } = setup();

    await add(V1, 2);

    expect(api.calls).toEqual(['POST /cart/items']);
    expect(queryClient.getQueryData(getGetCartQueryKey())).toMatchObject({
      summary: { itemCount: 2 },
    });
    expect(items()).toEqual([]);
  });

  it.each([
    ['account', ['POST /cart/items']],
    ['guest', ['POST /cart/preview']],
  ])('waits at start-up to learn whose cart it is: %s', async (who, calls) => {
    const api = cartApi({ [V1]: chestnut });
    server.use(
      ...(who === 'guest'
        ? guestHandlers()
        : [http.post(`${API}/auth/refresh`, () => HttpResponse.json({ accessToken: 'token' }))]),
    );

    await setup().add(V1, 1);

    expect(api.calls).toEqual(calls);
  });

  it('does not cache an answer that arrives after signing out', async () => {
    const api = cartApi({ [V1]: chestnut });
    useAuthStore.getState().setToken('token');
    server.use(
      http.post(`${API}/cart/items`, () => {
        useAuthStore.getState().clear();
        return undefined;
      }),
    );
    const { add, queryClient } = setup();

    await add(V1, 1);

    expect(api.calls).toEqual(['POST /cart/items']);
    expect(queryClient.getQueryData(getGetCartQueryKey())).toBeUndefined();
  });

  it('reports nothing of an answer that arrives after signing out', async () => {
    cartApi({ [V1]: { ...chestnut, stock: 1 } });
    useAuthStore.getState().setToken('token');
    server.use(
      http.post(`${API}/cart/items`, () => {
        useAuthStore.getState().clear();
        return undefined;
      }),
    );

    await setup().add(V1, 5);

    expect(useCartUiStore.getState().notices).toEqual([]);
  });

  it('rejects a change of a line that is gone', async () => {
    cartApi({ [V1]: chestnut });
    useAuthStore.getState().setToken('token');

    await expect(setup().update(V1, 2)).rejects.toBeInstanceOf(ApiError);
  });
});
