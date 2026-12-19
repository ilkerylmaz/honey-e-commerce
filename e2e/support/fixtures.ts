import { test as base, type Page } from '@playwright/test';
import { type Credentials, type Customer, registerCustomer, signIn } from './api.ts';
import { BrowserProblems } from './browser-problems.ts';
import { ADMIN } from './env.ts';

type Fixtures = {
  problems: BrowserProblems;
  /** A verified account of this test alone. */
  customer: Customer;
  /** `page`, signed in as `customer`. */
  customerPage: Page;
  /** Another browser, signed in as an admin. */
  adminPage: Page;
  /** Another browser, as somebody else or, without an account, as a guest. */
  openBrowser: (as?: Credentials) => Promise<Page>;
};

export const test = base.extend<Fixtures>({
  problems: [
    async ({}, use) => {
      const problems = new BrowserProblems();
      await use(problems);
      problems.verify();
    },
    { auto: true },
  ],

  context: async ({ context, problems }, use) => {
    problems.watch(context);
    await use(context);
  },

  customer: async ({ request }, use) => {
    await use(await registerCustomer(request));
  },

  customerPage: async ({ page, customer }, use) => {
    await signIn(page.request, customer);
    await use(page);
  },

  openBrowser: async ({ browser, problems }, use) => {
    const contexts: Awaited<ReturnType<typeof browser.newContext>>[] = [];
    await use(async (as) => {
      const context = await browser.newContext();
      contexts.push(context);
      problems.watch(context);
      if (as) {
        await signIn(context.request, as);
      }
      return context.newPage();
    });
    for (const context of contexts) {
      await context.close();
    }
  },

  adminPage: async ({ openBrowser }, use) => {
    await use(await openBrowser(ADMIN));
  },
});

export { expect } from '@playwright/test';
