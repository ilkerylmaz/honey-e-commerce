import type { AddressRequest, AddressResponse } from '@/shared/api/generated/model';

/** Spec F1-auth §6.1: at most 10 addresses per user. */
export const MAX_ADDRESSES = 10;

export const ADDRESSES_PATH = '/hesabim/adresler';

export const addressEditPath = (id: string) => `${ADDRESSES_PATH}/${id}/duzenle`;
export const addressDeletePath = (id: string) => `${ADDRESSES_PATH}/${id}/sil`;

/** What the list says after the form or the delete confirmation sent the user back to it. */
export type AddressNotice = { kind: 'saved' } | { kind: 'deleted'; title: string };

/** Navigation state carrying an AddressNotice. */
export const noticeState = (notice: AddressNotice) => ({ addressNotice: notice });

export function readAddressNotice(state: unknown): AddressNotice | null {
  if (typeof state !== 'object' || state === null || !('addressNotice' in state)) {
    return null;
  }
  const notice = (state as { addressNotice: unknown }).addressNotice;
  if (typeof notice !== 'object' || notice === null || !('kind' in notice)) {
    return null;
  }
  if (notice.kind === 'saved') {
    return { kind: 'saved' };
  }
  if (notice.kind === 'deleted' && 'title' in notice && typeof notice.title === 'string') {
    return { kind: 'deleted', title: notice.title };
  }
  return null;
}

/**
 * The PUT body that keeps an address as it is. PUT replaces the whole address, so changing one
 * thing (e.g. `isDefault`) still sends every field, the postal code included.
 */
export function toAddressRequest(address: AddressResponse): AddressRequest {
  return {
    title: address.title,
    fullName: address.fullName,
    phone: address.phone,
    districtId: address.districtId,
    addressLine: address.addressLine,
    ...(address.postalCode ? { postalCode: address.postalCode } : {}),
    isDefault: address.isDefault,
  };
}
