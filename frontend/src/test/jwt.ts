/** An unsigned JWT-shaped token with the given subject; the client never verifies signatures. */
export function fakeJwt(sub: string, extra: Record<string, unknown> = {}): string {
  const encode = (value: unknown) => {
    const bytes = new TextEncoder().encode(JSON.stringify(value));
    return btoa(String.fromCharCode(...bytes))
      .replace(/\+/g, '-')
      .replace(/\//g, '_')
      .replace(/=+$/, '');
  };
  return `${encode({ alg: 'none' })}.${encode({ sub, ...extra })}.signature`;
}
