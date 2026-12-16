import { afterEach, expect, it, vi } from 'vitest';
import { openBankPage } from './open-bank-page';

afterEach(() => vi.restoreAllMocks());

it('writes the bank’s page as a new document in place of this one', () => {
  const steps: string[] = [];
  // Typed after the other open(), the one of a window.
  vi.spyOn(document, 'open').mockImplementation(() => {
    steps.push('open');
    return null;
  });
  vi.spyOn(document, 'write').mockImplementation((html) => void steps.push(String(html)));
  vi.spyOn(document, 'close').mockImplementation(() => void steps.push('close'));

  openBankPage('<form id="bank"></form>');

  expect(steps).toEqual(['open', '<form id="bank"></form>', 'close']);
});
