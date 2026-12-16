/**
 * Puts the bank's 3D Secure page in place of this one (spec F4 §9): the document sends itself on to
 * the bank. The whole page rather than a frame, because banks refuse to be framed. The HTML never
 * goes through React.
 */
export function openBankPage(html: string): void {
  document.open();
  // After open(), which removes every listener. Going back may bring this document back from the
  // browser's cache, stuck on its way to the bank; the address is still the card page's.
  window.addEventListener('pageshow', (event) => {
    if (event.persisted) {
      window.location.reload();
    }
  });
  document.write(html);
  document.close();
}
