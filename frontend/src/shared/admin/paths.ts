/** Where admins handle the products; the dashboard and the products' own pages link to it. */
export const ADMIN_PRODUCTS_PATH = '/admin/urunler';

export const adminProductPath = (productId: string) => `${ADMIN_PRODUCTS_PATH}/${productId}`;

/** Where admins handle the accounts; the menu, the orders and the accounts' own pages link to it. */
export const ADMIN_USERS_PATH = '/admin/uyeler';

export const adminUserPath = (userId: string) =>
  `${ADMIN_USERS_PATH}/${encodeURIComponent(userId)}`;

/** What admins changed. */
export const ADMIN_AUDIT_PATH = '/admin/islem-kayitlari';

/** Everything admins ever changed on one entity; without an id on all of that type. */
export const adminHistoryPath = (entityType: string, entityId?: string) =>
  `${ADMIN_AUDIT_PATH}?${new URLSearchParams({
    type: entityType,
    ...(entityId && { entity: entityId }),
  }).toString()}`;

/** The store's settings. */
export const ADMIN_SETTINGS_PATH = '/admin/ayarlar';
