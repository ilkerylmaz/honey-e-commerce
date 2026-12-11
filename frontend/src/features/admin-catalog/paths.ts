export const PRODUCTS_PATH = '/admin/urunler';
export const NEW_PRODUCT_PATH = `${PRODUCTS_PATH}/yeni`;
export const CATEGORIES_PATH = '/admin/kategoriler';

export const productEditPath = (id: string) => `${PRODUCTS_PATH}/${id}`;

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
