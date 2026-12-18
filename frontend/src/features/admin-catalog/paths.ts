import { ADMIN_PRODUCTS_PATH, adminProductPath } from '@/shared/admin/paths';

export const PRODUCTS_PATH = ADMIN_PRODUCTS_PATH;
export const NEW_PRODUCT_PATH = `${PRODUCTS_PATH}/yeni`;
export const CATEGORIES_PATH = '/admin/kategoriler';

export const productEditPath = adminProductPath;

/** Navigation state the edit page reads once, right after the product was created. */
export const CREATED_STATE = { notice: 'productCreated' } as const;

export function arrivedAfterCreate(state: unknown): boolean {
  return (
    typeof state === 'object' &&
    state !== null &&
    'notice' in state &&
    state.notice === CREATED_STATE.notice
  );
}
