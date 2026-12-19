import { createProduct } from '../support/api.ts';
import { expect, test } from '../support/fixtures.ts';
import { mailText } from '../support/mailpit.ts';
import {
  CARDS,
  expectOrderStatus,
  expectPaid,
  fillInCard,
  payWith,
  placeOrder,
} from '../support/shop.ts';

test(
  'a customer orders and pays with 3D Secure',
  { tag: '@phone' },
  async ({ customerPage: page, customer, request }) => {
    const product = await createProduct(request, { stock: 5 });

    const number = await placeOrder(page, product);
    await payWith(page, CARDS.good);

    await expectPaid(page);
    await expect(page.getByText(number, { exact: true })).toBeVisible();
    await expectOrderStatus(page, number, 'Ödendi');
    await expect(page.getByText(product.name)).toBeVisible();
    const mail = await mailText(request, customer.email, `Siparişinizi aldık: ${number}`);
    expect(mail).toContain(product.name);
  },
);

test('a refused card leaves the order open for another one', async ({
  customerPage: page,
  request,
}) => {
  const product = await createProduct(request, { stock: 5 });
  const number = await placeOrder(page, product);

  await payWith(page, CARDS.insufficientFunds);

  await expect(
    page.getByRole('heading', { level: 1, name: 'Ödeme alınamadı, tekrar dene' }),
  ).toBeVisible();
  await expect(page.getByText(/bakiyesi veya limiti yetersiz/)).toBeVisible();
  await expectOrderStatus(page, number, 'Ödeme bekliyor');

  await page.getByRole('link', { name: 'Ödemeyi tamamla' }).click();
  await payWith(page, CARDS.good);

  await expectPaid(page);
  await expectOrderStatus(page, number, 'Ödendi');
});

test('going back from the bank’s page allows another try', async ({
  customerPage: page,
  request,
}) => {
  const product = await createProduct(request, { stock: 5 });
  await placeOrder(page, product);
  await fillInCard(page, CARDS.good);
  await page.getByRole('button', { name: /^Öde · / }).click();
  await expect(page.getByLabel('SMS kodu')).toBeVisible();

  await page.goBack();

  await expect(page.getByRole('heading', { level: 1, name: 'Kartla öde' })).toBeVisible();
  await expect(page.getByLabel('Kart numarası')).toHaveValue('');
  await payWith(page, CARDS.good);
  await expectPaid(page);
});

test('a wrong 3D Secure code charges nothing and can be repeated', async ({
  customerPage: page,
  request,
}) => {
  const product = await createProduct(request, { stock: 5 });
  const number = await placeOrder(page, product);

  await payWith(page, CARDS.good, '000000');

  await expect(
    page.getByRole('heading', { level: 1, name: 'Ödeme alınamadı, tekrar dene' }),
  ).toBeVisible();
  await expect(page.getByText(/3D Secure doğrulaması tamamlanamadı/)).toBeVisible();
  await expect(page.getByText('Kartından para çekilmedi', { exact: true })).toBeVisible();

  await page.getByRole('link', { name: 'Tekrar dene' }).click();
  await payWith(page, CARDS.good);

  await expectPaid(page);
  await expectOrderStatus(page, number, 'Ödendi');
});
