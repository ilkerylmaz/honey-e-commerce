import { describe, expect, it } from 'vitest';
import { cn } from './utils';

describe('cn', () => {
  it('keeps a design text size next to a text colour', () => {
    expect(cn('text-label text-ink')).toBe('text-label text-ink');
  });

  it('lets a later design text size or radius win', () => {
    expect(cn('text-sm text-label')).toBe('text-label');
    expect(cn('rounded-lg rounded-control')).toBe('rounded-control');
  });
});
