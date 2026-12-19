import { newCustomer } from '../support/api.ts';
import { expect, test } from '../support/fixtures.ts';
import { linkIn, mailText } from '../support/mailpit.ts';

test('a guest finds a product, signs up and keeps the cart', async ({
  page,
  request,
  openBrowser,
}) => {
  const customer = newCustomer();

  await test.step('search and filter', async () => {
    await page.goto('/');
    await page.getByRole('searchbox', { name: 'Ürün ara' }).fill('bal');
    await page.getByRole('button', { name: 'Ara', exact: true }).click();
    await expect(page.getByRole('heading', { level: 1, name: 'Arama sonuçları' })).toBeVisible();
    const results = page.getByRole('main');
    await expect(results.getByRole('link', { name: 'Çiçek Balı' }).first()).toBeVisible();
    // Not check(): the box follows the address bar, a moment after the click.
    await page.getByRole('checkbox', { name: 'Zonguldak' }).click();
    await expect(page.getByRole('checkbox', { name: 'Zonguldak' })).toBeChecked();
    await expect(results.getByRole('link', { name: 'Çiçek Balı' })).toHaveCount(0);
    await results.getByRole('link', { name: 'Kestane Balı' }).first().click();
    await expect(page.getByRole('heading', { level: 1, name: 'Kestane Balı' })).toBeVisible();
  });

  await test.step('add to the cart', async () => {
    await page.getByText('850 g').click();
    await page.getByRole('button', { name: 'Sepete ekle', exact: true }).click();
    const drawer = page.getByRole('dialog', { name: 'Sepetim' });
    await expect(drawer.getByText('Kestane Balı')).toBeVisible();
    await drawer.getByRole('link', { name: 'Sepete git' }).click();
    await page.getByRole('link', { name: 'Giriş yap ve devam et' }).click();
  });

  await test.step('sign up', async () => {
    await page.getByRole('link', { name: 'Üye ol' }).click();
    await page.getByLabel('Ad', { exact: true }).fill(customer.firstName);
    await page.getByLabel('Soyad', { exact: true }).fill(customer.lastName);
    await page.getByLabel('E-posta', { exact: true }).fill(customer.email);
    await page.getByLabel('Şifre', { exact: true }).fill(customer.password);
    await page.getByRole('checkbox', { name: /üyelik sözleşmesini/ }).check();
    await page.getByRole('checkbox', { name: /KVKK aydınlatma metnini/ }).check();
    await page.getByRole('button', { name: 'Hesap oluştur' }).click();
    await expect(page.getByRole('heading', { name: 'E-postanı doğrula' })).toBeVisible();
  });

  await test.step('verify the e-mail address', async () => {
    const mail = await mailText(request, customer.email, 'E-posta adresinizi doğrulayın');
    await page.goto(linkIn(mail, '/eposta-dogrula'));
    await page.getByLabel('Şifre', { exact: true }).fill(customer.password);
    await page.getByRole('button', { name: 'E-postamı doğrula' }).click();
    await expect(page.getByRole('heading', { name: 'E-postan doğrulandı' })).toBeVisible();
  });

  await test.step('sign in', async () => {
    await page.getByRole('link', { name: 'Giriş yap' }).click();
    await page.getByLabel('E-posta', { exact: true }).fill(customer.email);
    await page.getByLabel('Şifre', { exact: true }).fill(customer.password);
    const merged = page.waitForResponse('**/api/v1/cart/merge');
    await page.getByRole('button', { name: 'Giriş yap' }).click();
    expect((await merged).ok()).toBe(true);
    await expect(page.getByRole('button', { name: 'Sepet (1)' })).toBeVisible();
  });

  await test.step('the cart belongs to the account, not to the browser', async () => {
    const elsewhere = await openBrowser(customer);
    await elsewhere.goto('/sepet');
    const line = elsewhere.getByRole('listitem').filter({ hasText: 'Kestane Balı' });
    await expect(line).toContainText('850 g');
  });
});
