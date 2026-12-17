/** Addresses of an order's pages, which the checkout and the account both link to. */
export const ORDERS_PATH = '/hesabim/siparisler';

export const orderPath = (orderNumber: string) =>
  `${ORDERS_PATH}/${encodeURIComponent(orderNumber)}`;

export const cardPath = (orderNumber: string) => `/odeme/kart/${encodeURIComponent(orderNumber)}`;
