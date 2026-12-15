import { createSearchParams } from 'react-router';

/**
 * The `next` parameter if it is a path on this site, otherwise null. Only `/…` is accepted; `//host`
 * and `/\host` are rejected because browsers read them as another origin (open redirect).
 */
export function safeNextPath(raw: string | null): string | null {
  if (!raw || !raw.startsWith('/') || raw.startsWith('//')) {
    return null;
  }
  // Browsers treat `\` like `/` in URLs; control characters have no place in a path either.
  // eslint-disable-next-line no-control-regex -- matching control characters is the point
  if (/[\\\u0000-\u001f\u007f]/.test(raw)) {
    return null;
  }
  return raw;
}

/**
 * The login page address that returns to `path` afterwards.
 *
 * @param favorite id of a product to add to the favorites after signing in
 */
export function loginPathFor(path: string, { favorite }: { favorite?: string } = {}): string {
  const params = { next: path, ...(favorite !== undefined && { favorite }) };
  return `/giris?${createSearchParams(params).toString()}`;
}
