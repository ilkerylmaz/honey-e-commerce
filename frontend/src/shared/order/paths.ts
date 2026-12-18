import type { OrderStatus } from '@/shared/api/generated/model';

/** Addresses of an order's pages, which the checkout and the account both link to. */
export const ORDERS_PATH = '/hesabim/siparisler';

export const orderPath = (orderNumber: string) =>
  `${ORDERS_PATH}/${encodeURIComponent(orderNumber)}`;

/** Where admins handle the orders; the panel's menu and the orders' own pages link to it. */
export const ADMIN_ORDERS_PATH = '/admin/siparisler';

export const adminOrderPath = (orderNumber: string) =>
  `${ADMIN_ORDERS_PATH}/${encodeURIComponent(orderNumber)}`;

/** The admins' list with the orders in one state only. */
export const ordersWithStatusPath = (status: OrderStatus) =>
  `${ADMIN_ORDERS_PATH}?status=${status}`;

/** The admins' list with the orders whose refund has no result yet. */
export const OPEN_REFUNDS_PATH = `${ADMIN_ORDERS_PATH}?refund=open`;

/** The admins' list with the orders of one customer only. */
export const customerOrdersPath = (userId: string) =>
  `${ADMIN_ORDERS_PATH}?user=${encodeURIComponent(userId)}`;

export const cardPath = (orderNumber: string) => `/odeme/kart/${encodeURIComponent(orderNumber)}`;

/**
 * The order number in an address is anybody's text, and the API client puts it into a path as it is:
 * "../me" would ask another endpoint. Anything that cannot be a number comes back empty.
 */
export const readOrderNumber = (value: string | null | undefined) =>
  value && /^[A-Z0-9-]{1,40}$/.test(value) ? value : '';
