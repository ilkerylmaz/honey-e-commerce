/** Where admins handle the accounts; the menu, the orders and the accounts' own pages link to it. */
export const ADMIN_USERS_PATH = '/admin/uyeler';

export const adminUserPath = (userId: string) =>
  `${ADMIN_USERS_PATH}/${encodeURIComponent(userId)}`;
