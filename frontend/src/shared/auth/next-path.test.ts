import { describe, expect, it } from 'vitest';
import { loginPathFor, safeNextPath } from './next-path';

describe('safeNextPath', () => {
  it('accepts a path on this site, with its query', () => {
    expect(safeNextPath('/hesabim')).toBe('/hesabim');
    expect(safeNextPath('/hesabim/adresler?sayfa=2')).toBe('/hesabim/adresler?sayfa=2');
  });

  it.each([
    null,
    '',
    'hesabim',
    'https://evil.com',
    '//evil.com',
    '/\\evil.com',
    '/\\/evil.com',
    'javascript:alert(1)',
    '/a\nb',
  ])('rejects %j', (raw) => {
    expect(safeNextPath(raw)).toBeNull();
  });
});

describe('loginPathFor', () => {
  it('carries the path in the next parameter', () => {
    const url = new URL(loginPathFor('/hesabim?a=1&b=2'), 'http://localhost');

    expect(url.pathname).toBe('/giris');
    expect(url.searchParams.get('next')).toBe('/hesabim?a=1&b=2');
    expect(url.searchParams.has('favorite')).toBe(false);
  });

  it('can carry a product to add to the favorites', () => {
    expect(loginPathFor('/', { favorite: 'p1' })).toBe('/giris?next=%2F&favorite=p1');
  });
});
