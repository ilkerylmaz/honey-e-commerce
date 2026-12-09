import { describe, expect, it } from 'vitest';
import { fakeJwt } from '@/test/jwt';
import { sessionOwner, tokenSubject } from './jwt';

describe('tokenSubject', () => {
  it('reads sub from the base64url payload', () => {
    // "ü" and "?" make the base64url alphabet and padding matter.
    expect(tokenSubject(fakeJwt('kullanıcı-ü?>', { name: 'Ölçü' }))).toBe('kullanıcı-ü?>');
  });

  it.each([null, '', 'abc', 'a.b.c', 'a.bm90LWpzb24.c', `x.${btoa('{"sub":42}')}.y`])(
    'returns null for %j',
    (token) => {
      expect(tokenSubject(token)).toBeNull();
    },
  );

  it('treats every unreadable token as a different owner', () => {
    expect(sessionOwner('a.b.c')).not.toBe(sessionOwner('d.e.f'));
    expect(sessionOwner(null)).toBeNull();
  });
});
