import { describe, expect, it } from 'vitest';
import docs from '../../../docs/api-conventions.md?raw';
import tr from './locales/tr.json';

// docs/api-conventions.md holds the list of error codes; tr.json must keep up with it.
describe('error messages', () => {
  it('covers every code listed in docs/api-conventions.md', () => {
    const codes = [...docs.matchAll(/^\| `([A-Z_]+)` \| \d/gm)].map((match) => match[1]);

    expect(codes).toContain('REQUEST_NOT_SUPPORTED');
    expect(Object.keys(tr.errors)).toEqual(expect.arrayContaining(codes));
  });
});
