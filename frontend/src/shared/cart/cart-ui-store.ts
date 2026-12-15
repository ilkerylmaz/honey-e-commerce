import { create } from 'zustand';
import type { CartNoticeResponse } from '@/shared/api/generated/model';

type CartUiState = {
  drawerOpen: boolean;
  /**
   * Corrections the customer has not seen yet. The backend reports each one once, and the header
   * asks for the cart on every page, so they wait here until a cart view has shown them.
   */
  notices: CartNoticeResponse[];
  /** A cart view has shown `notices`; they go when the customer leaves it. */
  noticesSeen: boolean;
  /** The guest cart could not be merged; the account's cart is shown without it until a reload. */
  mergeFailed: boolean;
  openDrawer: () => void;
  addNotices: (notices: CartNoticeResponse[]) => void;
  markNoticesSeen: () => void;
  /** The drawer closed or the page changed. */
  leaveCart: () => void;
  setMergeFailed: (failed: boolean) => void;
  reset: () => void;
};

const initial = { drawerOpen: false, notices: [], noticesSeen: false, mergeFailed: false };

/** Corrections only. OUT_OF_STOCK is not one: it shows on the line for as long as it lasts. */
export const corrections = (notices: CartNoticeResponse[]) =>
  notices.filter((notice) => notice.code !== 'OUT_OF_STOCK');

export const useCartUiStore = create<CartUiState>()((set) => ({
  ...initial,
  openDrawer: () => set({ drawerOpen: true }),
  addNotices: (incoming) =>
    set((state) => {
      const fresh = corrections(incoming);
      if (fresh.length === 0) {
        return state;
      }
      const replaced = new Set(fresh.map((notice) => notice.variantId));
      return {
        notices: [...state.notices.filter((notice) => !replaced.has(notice.variantId)), ...fresh],
        noticesSeen: false,
      };
    }),
  markNoticesSeen: () => set({ noticesSeen: true }),
  leaveCart: () =>
    set((state) => ({
      drawerOpen: false,
      ...(state.noticesSeen && { notices: [], noticesSeen: false }),
    })),
  setMergeFailed: (mergeFailed) => set({ mergeFailed }),
  reset: () => set(initial),
}));
