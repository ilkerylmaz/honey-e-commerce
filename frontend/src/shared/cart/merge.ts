import type { QueryClient } from '@tanstack/react-query';
import i18n from '@/i18n';
import { mergeCart } from '@/shared/api/generated/endpoints/cart/cart';
import { useAuthStore } from '@/shared/auth/auth-store';
import { showToast } from '@/shared/ui/toast-store';
import { currentOwner, inOrder, storeAccountCart } from './cart-cache';
import { cartNoticeText } from './cart-notice-text';
import { corrections, useCartUiStore } from './cart-ui-store';
import { useGuestCartStore } from './guest-cart-store';

let merging: Promise<void> | null = null;

async function merge(queryClient: QueryClient): Promise<void> {
  const { mergeId, items } = useGuestCartStore.getState();
  const owner = currentOwner();
  if (mergeId === null || items.length === 0 || owner === null) {
    return;
  }
  const cart = await mergeCart({ mergeId, items });
  // First the cache, then the guest cart: emptying it lets useCart read the account's cart.
  const stillSignedIn = await storeAccountCart(queryClient, cart, owner);
  if (useGuestCartStore.getState().mergeId === mergeId) {
    useGuestCartStore.getState().clear();
  }
  const notices = corrections(cart.notices);
  if (stillSignedIn && notices.length > 0) {
    showToast({
      title: i18n.t('cart.notices.title'),
      lines: notices.map((notice) => cartNoticeText(notice, i18n.t)),
    });
  }
}

/**
 * Moves the guest cart into the account's cart whenever a session starts: by signing in, at
 * start-up or through another tab (spec F3 §5.2, §9). Single flight. If it fails the guest cart
 * stays, and the next page load tries again with the same `mergeId`, which the backend counts once.
 *
 * Returns the unsubscribe function.
 */
export function mergeGuestCartOnSignIn(queryClient: QueryClient): () => void {
  const start = () => {
    if (useAuthStore.getState().status !== 'authenticated' || merging) {
      return;
    }
    useCartUiStore.getState().setMergeFailed(false);
    merging = inOrder(() => merge(queryClient))
      .catch(() => {
        // Signed out meanwhile: the guest cart is gone and there is nobody to tell.
        if (useAuthStore.getState().status === 'authenticated') {
          useCartUiStore.getState().setMergeFailed(true);
          showToast({ tone: 'error', title: i18n.t('cart.mergeFailed') });
        }
      })
      .finally(() => {
        merging = null;
      });
  };
  start();
  return useAuthStore.subscribe((state, previous) => {
    if (state.status === 'authenticated' && previous.status !== 'authenticated') {
      start();
    }
  });
}

/** After a sign-out nothing of the cart may be left for the next person (spec F3 §3 "Çıkış"). */
export function forgetCart(): void {
  useGuestCartStore.getState().clear();
  useCartUiStore.getState().reset();
}
