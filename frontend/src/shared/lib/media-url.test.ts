import { describe, expect, it } from 'vitest';
import { mediaUrl } from './media-url';

describe('mediaUrl', () => {
  it('keeps absolute http(s) URLs', () => {
    expect(mediaUrl('https://cdn.example.com/products/a.webp')).toBe(
      'https://cdn.example.com/products/a.webp',
    );
    expect(mediaUrl('http://localhost:8080/media/products/a.webp')).toBe(
      'http://localhost:8080/media/products/a.webp',
    );
  });

  it('resolves a root path against the API', () => {
    expect(mediaUrl('/media/products/a.webp')).toBe('http://localhost:8080/media/products/a.webp');
  });

  it.each([
    null,
    undefined,
    '',
    'javascript:alert(1)',
    'data:image/png;base64,AA',
    '//evil.example/a.png',
    'a.png',
  ])('refuses %j', (url) => {
    expect(mediaUrl(url)).toBeUndefined();
  });
});
