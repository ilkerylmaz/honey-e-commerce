// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { imageFileProblem, MAX_IMAGE_BYTES, moveItem } from './images';

const file = (type: string, size: number, name = 'photo') =>
  new File([new Uint8Array(size)], name, { type });

describe('imageFileProblem', () => {
  it.each(['image/jpeg', 'image/png', 'image/webp'])('accepts %s up to 5 MB', (type) => {
    expect(imageFileProblem(file(type, MAX_IMAGE_BYTES))).toBeNull();
  });

  it.each(['image/svg+xml', 'image/gif', 'application/pdf'])('refuses %j', (type) => {
    expect(imageFileProblem(file(type, 10))).toBe('IMAGE_UNSUPPORTED_TYPE');
  });

  it('refuses a file over 5 MB', () => {
    expect(imageFileProblem(file('image/png', MAX_IMAGE_BYTES + 1))).toBe('IMAGE_TOO_LARGE');
  });

  describe('without a type from the browser', () => {
    it.each(['bal.webp', 'BAL.JPG', 'bal.jpeg', 'bal.png', 'photo', '.webp'])(
      'leaves %j to the server',
      (name) => {
        expect(imageFileProblem(file('', 10, name))).toBeNull();
      },
    );

    it.each(['bal.gif', 'rapor.pdf', 'logo.svg'])('refuses %j by its extension', (name) => {
      expect(imageFileProblem(file('', 10, name))).toBe('IMAGE_UNSUPPORTED_TYPE');
    });

    it('still checks the size', () => {
      expect(imageFileProblem(file('', MAX_IMAGE_BYTES + 1, 'bal.webp'))).toBe('IMAGE_TOO_LARGE');
    });
  });
});

describe('moveItem', () => {
  it('moves one item and keeps the others in order', () => {
    expect(moveItem(['a', 'b', 'c', 'd'], 3, 0)).toEqual(['d', 'a', 'b', 'c']);
    expect(moveItem(['a', 'b', 'c'], 0, 1)).toEqual(['b', 'a', 'c']);
  });
});
