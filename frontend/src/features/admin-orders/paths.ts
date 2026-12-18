import { ADMIN_ORDERS_PATH } from '@/shared/order/paths';

export const adminOrderPath = (number: string) =>
  `${ADMIN_ORDERS_PATH}/${encodeURIComponent(number)}`;

/** The list with the orders of one customer only. */
export const customerOrdersPath = (userId: string) =>
  `${ADMIN_ORDERS_PATH}?user=${encodeURIComponent(userId)}`;
