import type { QueryClient } from '@tanstack/react-query';
import { getGetCartQueryKey } from '@/shared/api/generated/endpoints/cart/cart';
import type { CartItemRequest, CartResponse } from '@/shared/api/generated/model';
import { useAuthStore } from '@/shared/auth/auth-store';
import { sessionOwner } from '@/shared/auth/jwt';
import { useGuestCartStore } from './guest-cart-store';

/** The calculated guest cart is cached per content, so a changed cart never shows old totals. */
export const guestCartQueryKey = (items: CartItemRequest[]) => ['guest-cart', items] as const;

export const itemsOf = (cart: CartResponse): CartItemRequest[] =>
  cart.lines.map(({ variantId, quantity }) => ({ variantId, quantity }));

export const sameItems = (a: CartItemRequest[], b: CartItemRequest[]) =>
  a.length === b.length &&
  a.every(
    (item, index) => item.variantId === b[index]?.variantId && item.quantity === b[index]?.quantity,
  );

/** Keeps a calculated guest cart: the corrected lines in the browser, the answer in the cache. */
export function storeGuestCart(queryClient: QueryClient, cart: CartResponse): void {
  const items = itemsOf(cart);
  queryClient.setQueryData(guestCartQueryKey(items), cart);
  useGuestCartStore.getState().replaceItems(items);
}

export const currentOwner = () => sessionOwner(useAuthStore.getState().accessToken);

/**
 * Caches the account's cart from a write's answer, unless the session has changed since. Returns
 * whether it did: if not, the answer is somebody else's and nothing of it may be shown.
 */
export async function storeAccountCart(
  queryClient: QueryClient,
  cart: CartResponse,
  owner: string | null,
): Promise<boolean> {
  // A read that started before the write would overwrite the newer answer.
  await queryClient.cancelQueries({ queryKey: getGetCartQueryKey() });
  if (owner === null || owner !== currentOwner()) {
    return false;
  }
  queryClient.setQueryData(getGetCartQueryKey(), cart);
  return true;
}

let last: Promise<unknown> = Promise.resolve();

/** Runs the writes of this tab one after the other, so the last answer is the newest cart. */
export function inOrder<T>(task: () => Promise<T>): Promise<T> {
  const run = last.then(task);
  last = run.catch(() => {});
  return run;
}
