const UUID = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

/**
 * Ids in an address are anybody's text, and the API client puts them into a path as they are:
 * "../me" would ask another endpoint.
 */
export const isUuid = (value: string | null | undefined): value is string => UUID.test(value ?? '');
