import { z } from 'zod';
import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import type { CartItemRequest } from '@/shared/api/generated/model';

/** Pieces of one variant in a cart (spec F3 §3). The backend checks it as well. */
export const MAX_QUANTITY = 10;
/** Different variants in a cart. */
export const MAX_LINES = 30;

export const GUEST_CART_KEY = 'kovan.cart.v1';

/** What the browser remembers: never a price, a name or a picture (spec F3 §3). */
const storedCartSchema = z.object({
  mergeId: z.uuid().nullable(),
  items: z
    .array(
      z.object({
        variantId: z.uuid(),
        quantity: z.int().min(1).max(MAX_QUANTITY),
      }),
    )
    .max(MAX_LINES),
});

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
        const parsed = storedCartSchema.safeParse(stored);
        return parsed.success ? { ...current, ...parsed.data } : current;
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
