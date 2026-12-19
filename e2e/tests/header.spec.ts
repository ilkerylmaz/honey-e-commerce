import { expect, test } from '../support/fixtures.ts';

test('the header stays on one row when the shop has more categories', async ({
  customerPage: page,
}) => {
  await page.setViewportSize({ width: 1280, height: 720 });
  // Only for this browser: the other tests run at the same time.
  await page.route('**/api/v1/categories', async (route) => {
    const response = await route.fetch();
    const categories = (await response.json()) as object[];
    const more = { ...categories[0], id: 'more', slug: 'cicek-ballari', name: 'Çiçek balları' };
    await route.fulfill({ response, json: [...categories, more] });
  });
  await page.goto('/');
  const header = page.getByRole('banner');
  await expect(header.getByRole('link', { name: 'Çiçek balları' })).toBeVisible();
  await expect(header.getByRole('button', { name: 'Oturumu kapat' })).toBeVisible();

  const cart = (await header.getByRole('button', { name: /^Sepet/ }).boundingBox())!;
  const search = (await header.getByRole('searchbox').boundingBox())!;
  const menu = (await header.getByRole('navigation').boundingBox())!;

  // Beside each other, and the menu itself has not been broken in two.
  expect(search.y).toBeLessThan(cart.y + cart.height);
  expect(menu.height).toBeLessThan(60);
});
