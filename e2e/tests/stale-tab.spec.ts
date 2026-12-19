import type { Page } from '@playwright/test';
import type { BrowserProblems } from '../support/browser-problems.ts';
import { expect, test } from '../support/fixtures.ts';

/** The file of the information pages, as after a deploy that renamed it: it is gone `times` times. */
async function removePageFile(page: Page, problems: BrowserProblems, times: number) {
  const requests = { count: 0 };
  await page.route(/\/assets\/InfoPage-[^/]+\.js$/, async (route) => {
    requests.count += 1;
    if (requests.count > times) {
      return route.continue();
    }
    problems.expectFailure(404, new URL(route.request().url()).pathname);
    return route.fulfill({ status: 404, contentType: 'text/plain', body: 'Not found' });
  });
  return requests;
}

const faqLink = (page: Page) =>
  page.getByRole('contentinfo').getByRole('link', { name: 'Sık sorulan sorular' });

test('a tab from before a deploy reloads itself and opens the page', async ({ page, problems }) => {
  await page.goto('/');
  const requests = await removePageFile(page, problems, 1);

  await faqLink(page).click();

  await expect(page.getByRole('heading', { level: 1, name: 'Sık sorulan sorular' })).toBeVisible();
  await expect(page).toHaveURL('/sss');
  expect(requests.count).toBe(2);
});

test('a page file that stays missing ends on the error page', async ({ page, problems }) => {
  await page.goto('/');
  const requests = await removePageFile(page, problems, Infinity);

  await faqLink(page).click();

  await expect(page.getByRole('heading', { name: 'Bir şeyler ters gitti' })).toBeVisible();
  expect(requests.count).toBe(2);

  await page.getByRole('link', { name: 'Ana sayfa' }).click();
  await expect(page.getByRole('contentinfo')).toBeVisible();
  await expect(page).toHaveURL('/');
});
