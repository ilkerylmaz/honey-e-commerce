import { AxeBuilder } from '@axe-core/playwright';
import { expect, type Page } from '@playwright/test';

/** WCAG 2.1, levels A and AA (spec F6 §6.4). */
const RULES = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];

/** What axe calls `serious` and `critical`; the lesser findings do not fail a test. */
const FAILING = ['serious', 'critical'];

/** Everything has been loaded and stands still: half faded in, a text has the contrast of neither state. */
async function settle(page: Page): Promise<void> {
  // eslint-disable-next-line playwright/no-raw-locators -- "still loading" has no role
  await expect(page.locator('[aria-busy="true"]')).toHaveCount(0);
  await page.evaluate(async () => {
    await document.fonts.ready;
    const finite = document
      .getAnimations()
      .filter((animation) => animation.effect?.getComputedTiming().endTime !== Infinity);
    await Promise.allSettled(finite.map((animation) => animation.finished));
  });
}

/**
 * Scans what the page shows now. Does not stop the test, so that one run reports every page.
 *
 * @param name what the report calls this state of the page
 */
export async function expectAccessible(page: Page, name: string): Promise<void> {
  await settle(page);
  const { violations } = await new AxeBuilder({ page }).withTags(RULES).analyze();
  const found = violations
    .filter(({ impact }) => impact && FAILING.includes(impact))
    .flatMap(({ id, nodes }) =>
      nodes.map((node) => `${id}: ${node.target.join(' ')} — ${node.failureSummary}`),
    );
  expect.soft(found, `accessibility of ${name}`).toEqual([]);
}
