import { useCallback, useEffect, useRef, useState } from 'react';
import { useUpdateCartItem } from '@/shared/cart/cart-actions';

/** Presses closer together than this become one request. */
const SETTLE_MS = 350;

/**
 * The quantity of a line while the customer changes it: shown at once, sent when the presses stop,
 * and back to the cart's own value when the answer is there (or the request has failed).
 */
export function useLineQuantity(variantId: string, quantity: number) {
  const [wanted, setWanted] = useState<number | null>(null);
  const update = useUpdateCartItem();
  const { mutate } = update;
  const pending = useRef<{ value: number; timer: ReturnType<typeof setTimeout> } | null>(null);

  const send = useCallback(() => {
    if (!pending.current) {
      return;
    }
    const { value, timer } = pending.current;
    clearTimeout(timer);
    pending.current = null;
    mutate(
      { variantId, quantity: value },
      { onSettled: () => setWanted((current) => (current === value ? null : current)) },
    );
  }, [mutate, variantId]);

  // Closing the drawer or leaving the page right after a press must not lose it.
  useEffect(() => send, [send]);

  return {
    value: wanted ?? quantity,
    error: update.error,
    change: (value: number) => {
      setWanted(value);
      if (pending.current) {
        clearTimeout(pending.current.timer);
      }
      pending.current = { value, timer: setTimeout(send, SETTLE_MS) };
    },
    /** Drops an unsent change, e.g. because the line is being removed. */
    cancel: () => {
      if (pending.current) {
        clearTimeout(pending.current.timer);
        pending.current = null;
      }
    },
  };
}
