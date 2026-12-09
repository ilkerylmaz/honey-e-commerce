/**
 * The `sub` claim of a JWT, read without verifying anything: only to notice that the signed-in
 * user changed. Null for anything that does not parse.
 */
export function tokenSubject(token: string | null): string | null {
  const payload = token?.split('.')[1];
  if (!payload) {
    return null;
  }
  try {
    const base64 = payload.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const binary = atob(padded);
    const bytes = Uint8Array.from(binary, (char) => char.charCodeAt(0));
    const claims: unknown = JSON.parse(new TextDecoder().decode(bytes));
    if (typeof claims === 'object' && claims !== null) {
      const sub = (claims as Record<string, unknown>).sub;
      return typeof sub === 'string' && sub !== '' ? sub : null;
    }
    return null;
  } catch {
    return null;
  }
}

/** Who a token belongs to; an unreadable token counts as its own user, so it never matches another. */
export function sessionOwner(token: string | null): string | null {
  if (token === null) {
    return null;
  }
  return tokenSubject(token) ?? `unreadable:${token}`;
}
