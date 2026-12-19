import { createProduct } from '../support/api.ts';
import { expect, test } from '../support/fixtures.ts';
import { CARDS, expectPaid, fillInCard, payWith, placeOrder } from '../support/shop.ts';

/** Every other test fails on a violation (support/browser-problems.ts); this one makes sure that there is a policy. */
test('the built shop has a Content Security Policy', async ({ page }) => {
  await page.goto('/');
  // eslint-disable-next-line playwright/no-raw-locators -- a meta tag has no role
  const policy = page.locator('meta[http-equiv="Content-Security-Policy"]');
  await expect(policy).toHaveAttribute('content', /^default-src 'none'; script-src 'self'; /);
});

test('the card page sends no form of an unexpected bank page', async ({
  customerPage: page,
  request,
}) => {
  const product = await createProduct(request, { stock: 5 });
  await placeOrder(page, product);
  const payments = /\/api\/v1\/orders\/[^/]+\/payments$/;
  await page.route(payments, async (route) => {
    if (route.request().method() !== 'POST') {
      return route.continue();
    }
    const threeDsHtml = `<form method="post" action="https://bank.example/3ds"></form>
      <script>document.forms[0].submit()</script>`;
    return route.fulfill({ response: await route.fetch(), json: { threeDsHtml } });
  });

  await fillInCard(page, CARDS.good);
  await page.getByRole('button', { name: /^Öde · / }).click();

  await expect(page.getByText('Ödeme başlatılamadı. Tekrar dene.')).toBeVisible();
  await expect(page).toHaveURL(/\/odeme\/kart\//);

  await page.unroute(payments);
  await payWith(page, CARDS.good);
  await expectPaid(page);
});
