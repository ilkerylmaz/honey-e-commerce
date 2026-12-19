import { useRef } from 'react';

/*
 * A new page in a single-page app leaves the focus on a link that is gone, and a screen reader says nothing. So the
 * focus goes to the page's heading, as after a full page load the reading starts there (spec F6 §6.4).
 */

/** Marks the heading that names the page where that is not the first one, such as the sections of "Hesabım". */
export const PAGE_HEADING = { 'data-page-heading': '' } as const;

/** How many pages have taken the focus. */
let moves = 0;

/** Not the scroll position: that is ScrollRestoration's. */
export function focusPage(): void {
  const main = document.getElementById('content');
  const target =
    main?.querySelector<HTMLElement>('[data-page-heading]') ?? main?.querySelector('h1') ?? main;
  if (target) {
    moves += 1;
    target.tabIndex = -1;
    target.focus({ preventScroll: true });
  }
}

type ModalFocus = {
  onOpenAutoFocus?: (event: Event) => void;
  onCloseAutoFocus?: (event: Event) => void;
};

/**
 * For the content of a modal: where the focus goes when it has closed. Radix only knows the button when it is a
 * `Trigger`; most modals here are opened by state.
 *
 * - The button that opened it, as usual.
 * - The heading, when a link in the modal has led to another page or when the button is gone, such as "Sil".
 */
export function useModalFocus({ onOpenAutoFocus, onCloseAutoFocus }: ModalFocus): ModalFocus {
  const opening = useRef<{ from: Element | null; moves: number }>({ from: null, moves });
  return {
    onOpenAutoFocus: (event) => {
      opening.current = { from: document.activeElement, moves };
      onOpenAutoFocus?.(event);
    },
    onCloseAutoFocus: (event) => {
      onCloseAutoFocus?.(event);
      const { from } = opening.current;
      // Safari does not focus a button it clicks: leave it to Radix.
      if (event.defaultPrevented || from === document.body) {
        return;
      }
      event.preventDefault();
      if (moves === opening.current.moves && from instanceof HTMLElement && from.isConnected) {
        from.focus();
      } else {
        focusPage();
      }
    },
  };
}
