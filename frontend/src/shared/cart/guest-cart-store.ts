import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import type { CartItemRequest } from '@/shared/api/generated/model';
import { isUuid } from '@/shared/lib/uuid';

/** Pieces of one variant in a cart (spec F3 §3). The backend checks it as well. */
export const MAX_QUANTITY = 10;
/** Different variants in a cart. */
export const MAX_LINES = 30;

export const GUEST_CART_KEY = 'kovan.cart.v1';

type StoredCart = { mergeId: string | null; items: CartItemRequest[] };

const isObject = (value: unknown): value is Record<string, unknown> =>
  typeof value === 'object' && value !== null;

function isItem(value: unknown): value is CartItemRequest {
  return (
    isObject(value) &&
    typeof value.variantId === 'string' &&
    isUuid(value.variantId) &&
    Number.isInteger(value.quantity) &&
    Number(value.quantity) >= 1 &&
    Number(value.quantity) <= MAX_QUANTITY
  );
}

/**
 * What the browser remembers: never a price, a name or a picture (spec F3 §3). Null if it is not a
 * valid cart. Checked by hand because every visitor loads this file, and zod is large (spec F6 §5.3).
 */
function readStoredCart(stored: unknown): StoredCart | null {
  if (!isObject(stored)) {
    return null;
  }
  const { mergeId, items } = stored;
  if (mergeId !== null && !(typeof mergeId === 'string' && isUuid(mergeId))) {
    return null;
  }
  if (!Array.isArray(items) || items.length > MAX_LINES || !items.every(isItem)) {
    return null;
  }
  // Only the known fields: they are sent to the backend.
  return { mergeId, items: items.map(({ variantId, quantity }) => ({ variantId, quantity })) };
}

type GuestCartState = {
  /** Made with the first item. Merging the same id twice adds the quantities once (spec §5.2). */
  mergeId: string | null;
  items: CartItemRequest[];
  replaceItems: (items: CartItemRequest[]) => void;
  clear: () => void;
};

/** The cart of a visitor who is not signed in, in localStorage. An account's cart is never here. */
export const useGuestCartStore = create<GuestCartState>()(
  persist(
    (set) => ({
      mergeId: null,
      items: [],
      replaceItems: (items) =>
        set((state) => ({
          items,
          mergeId: items.length === 0 ? null : (state.mergeId ?? crypto.randomUUID()),
        })),
      clear: () => set({ mergeId: null, items: [] }),
    }),
    {
      name: GUEST_CART_KEY,
      partialize: ({ mergeId, items }) => ({ mergeId, items }),
      // Anybody can edit localStorage: anything that is not a valid cart is ignored.
      merge: (stored, current) => {
        const cart = readStoredCart(stored);
        return cart ? { ...current, ...cart } : current;
      },
    },
  ),
);

/** Follows changes another tab makes. Returns the unsubscribe function. */
export function syncGuestCartAcrossTabs(): () => void {
  const onStorage = (event: StorageEvent) => {
    if (event.key === GUEST_CART_KEY) {
      void useGuestCartStore.persist.rehydrate();
    }
  };
  window.addEventListener('storage', onStorage);
  return () => window.removeEventListener('storage', onStorage);
}
