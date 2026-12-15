import { type QueryClient, useMutation, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '@/shared/api/api-error';
import {
  addCartItem,
  getGetCartQueryKey,
  previewCart,
  removeCartItem,
  updateCartItem,
} from '@/shared/api/generated/endpoints/cart/cart';
import type { CartItemRequest, CartResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { bootstrapSession } from '@/shared/auth/session';
import { currentOwner, inOrder, storeAccountCart, storeGuestCart } from './cart-cache';
import { useCartUiStore } from './cart-ui-store';
import { MAX_LINES, MAX_QUANTITY, useGuestCartStore } from './guest-cart-store';

/*
 * Changing the cart: an account's on the server, a guest's in the browser after the backend has
 * calculated it (POST /cart/preview). Both fail with the same error codes and change nothing then.
 */

const isSignedIn = () => useAuthStore.getState().status === 'authenticated';

async function changeAccountCart(
  queryClient: QueryClient,
  request: () => Promise<CartResponse>,
): Promise<void> {
  const owner = currentOwner();
  const cart = await request();
  if (await storeAccountCart(queryClient, cart, owner)) {
    useCartUiStore.getState().addNotices(cart.notices);
  }
}

/** @param check throws if the calculated cart must not be kept */
async function changeGuestCart(
  queryClient: QueryClient,
  items: CartItemRequest[],
  check?: (cart: CartResponse) => void,
): Promise<void> {
  if (items.length === 0) {
    useGuestCartStore.getState().clear();
    return;
  }
  const cart = await previewCart({ items });
  check?.(cart);
  storeGuestCart(queryClient, cart);
  useCartUiStore.getState().addNotices(cart.notices);
}

const conflict = (code: string) => new ApiError(409, { code });

async function addAsGuest(queryClient: QueryClient, added: CartItemRequest): Promise<void> {
  const { variantId } = added;
  const items = useGuestCartStore.getState().items;
  const existing = items.find((item) => item.variantId === variantId);
  if (!existing && items.length >= MAX_LINES) {
    throw conflict('CART_LINE_LIMIT_REACHED');
  }
  const sum = (existing?.quantity ?? 0) + added.quantity;
  const item = { variantId, quantity: Math.min(sum, MAX_QUANTITY) };
  const next = existing
    ? items.map((other) => (other.variantId === variantId ? item : other))
    : [...items, item];

  let productName: string | undefined;
  let quantity = 0;
  await changeGuestCart(queryClient, next, (cart) => {
    const line = cart.lines.find((other) => other.variantId === variantId);
    if (!line) {
      throw conflict('CART_ITEM_UNAVAILABLE');
    }
    if (line.stockStatus === 'OUT_OF_STOCK') {
      throw conflict('CART_ITEM_OUT_OF_STOCK');
    }
    ({ productName, quantity } = line);
  });
  // The backend only saw the cut quantity, so a cut to the limit is reported here.
  if (sum > MAX_QUANTITY && quantity === MAX_QUANTITY) {
    useCartUiStore
      .getState()
      .addNotices([{ code: 'QUANTITY_REDUCED', variantId, productName, quantity }]);
  }
}

/** Waits for the start-up refresh to say whose cart it is, then for the writes before it. */
async function change(asAccount: () => Promise<void>, asGuest: () => Promise<void>) {
  await bootstrapSession();
  return inOrder(() => (isSignedIn() ? asAccount() : asGuest()));
}

/** Adds pieces of a variant. Rejects with `CART_ITEM_*` or `CART_LINE_LIMIT_REACHED`. */
export function useAddToCart() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (item: CartItemRequest) =>
      change(
        () => changeAccountCart(queryClient, () => addCartItem(item)),
        () => addAsGuest(queryClient, item),
      ),
  });
}

/** Sets the quantity of a line. */
export function useUpdateCartItem() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ variantId, quantity }: CartItemRequest) =>
      change(
        () => changeAccountCart(queryClient, () => updateCartItem(variantId, { quantity })),
        () =>
          changeGuestCart(
            queryClient,
            useGuestCartStore
              .getState()
              .items.map((item) => (item.variantId === variantId ? { variantId, quantity } : item)),
          ),
      ),
    onError: (error) => {
      // The line is gone, e.g. removed in another tab.
      if (error instanceof ApiError && error.status === 404) {
        void queryClient.invalidateQueries({ queryKey: getGetCartQueryKey() });
      }
    },
  });
}

export function useRemoveCartItem() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (variantId: string) =>
      change(
        () => changeAccountCart(queryClient, () => removeCartItem(variantId)),
        () =>
          changeGuestCart(
            queryClient,
            useGuestCartStore.getState().items.filter((item) => item.variantId !== variantId),
          ),
      ),
  });
}
