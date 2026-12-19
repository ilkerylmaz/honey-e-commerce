import { expect, type BrowserContext, type ConsoleMessage } from '@playwright/test';

type ExpectedFailure = { status: number; path: string };

/**
 * Collects what the browser complains about: errors in the console, which include violations of the Content Security
 * Policy, and exceptions nobody caught. A test with any of them fails (spec F6 §4).
 */
export class BrowserProblems {
  private readonly found: string[] = [];
  private readonly expected: ExpectedFailure[] = [
    // How the shop finds out that a visitor is a guest: the answer to the first request of every page load.
    { status: 401, path: '/api/v1/auth/refresh' },
  ];

  watch(context: BrowserContext): void {
    context.on('console', (message) => {
      if (message.type() === 'error' && !this.isExpected(message)) {
        this.found.push(`${message.text()} (${message.location().url})`);
      }
    });
    context.on('weberror', (error) => {
      this.found.push(`Uncaught: ${error.error().stack ?? error.error().message}`);
    });
  }

  /** The browser logs every 4xx as an error. The test says which ones belong to it. */
  expectFailure(status: number, path: string): void {
    this.expected.push({ status, path });
  }

  verify(): void {
    expect(this.found, 'errors in the browser console').toEqual([]);
  }

  private isExpected(message: ConsoleMessage): boolean {
    const { url } = message.location();
    return this.expected.some(
      ({ status, path }) =>
        message.text().startsWith('Failed to load resource') &&
        message.text().includes(`status of ${status}`) &&
        URL.canParse(url) &&
        new URL(url).pathname === path,
    );
  }
}
