import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  getCart,
  getGetCartQueryKey,
  previewCart,
} from '@/shared/api/generated/endpoints/cart/cart';
import type { CartResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { currentOwner, guestCartQueryKey, itemsOf, sameItems, storeGuestCart } from './cart-cache';
import { useCartUiStore } from './cart-ui-store';
import { useGuestCartStore } from './guest-cart-store';

/**
 * The cart to show: the account's when signed in, otherwise the browser's, calculated by the
 * backend. `cart` is null for a guest without items, which needs no request. Corrections the
 * answers report go to the cart UI store; read them there, not from `cart.notices`.
 */
export function useCart() {
  const queryClient = useQueryClient();
  const status = useAuthStore((state) => state.status);
  const items = useGuestCartStore((state) => state.items);
  const mergeFailed = useCartUiStore((state) => state.mergeFailed);

  const signedIn = status === 'authenticated';
  const guest = status === 'anonymous';
  // Reading before the merge would show, and cache, a cart without the guest's items.
  const merging = signedIn && items.length > 0 && !mergeFailed;

  const account = useQuery({
    queryKey: getGetCartQueryKey(),
    queryFn: async ({ signal }) => {
      const owner = currentOwner();
      const cart = await getCart({ signal });
      if (owner === currentOwner()) {
        useCartUiStore.getState().addNotices(cart.notices);
      }
      return cart;
    },
    enabled: signedIn && !merging,
  });

  const preview = useQuery({
    queryKey: guestCartQueryKey(items),
    queryFn: async ({ signal }): Promise<CartResponse> => {
      const cart = await previewCart({ items }, { signal });
      // Keep the corrections, unless the cart has changed while the request was on its way.
      if (
        !sameItems(itemsOf(cart), items) &&
        sameItems(useGuestCartStore.getState().items, items)
      ) {
        storeGuestCart(queryClient, cart);
        useCartUiStore.getState().addNotices(cart.notices);
      }
      return cart;
    },
    enabled: guest && items.length > 0,
    placeholderData: keepPreviousData,
  });

  if (guest && items.length === 0) {
    return { cart: null, itemCount: 0, isPending: false, error: null, retry: () => {} };
  }
  const query = signedIn ? account : preview;
  const cart = guest || (signedIn && !merging) ? query.data : undefined;
  return {
    cart,
    /** For the header: a guest's own count until the backend has answered. */
    itemCount:
      cart?.summary.itemCount ??
      (signedIn ? 0 : items.reduce((sum, item) => sum + item.quantity, 0)),
    isPending: cart === undefined && !query.isError,
    error: cart === undefined ? query.error : null,
    retry: () => void query.refetch(),
  };
}
