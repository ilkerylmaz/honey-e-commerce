import { expect, test } from '../support/fixtures.ts';
import { linkIn, mailText } from '../support/mailpit.ts';

test('a forgotten password is replaced over the link in the mail', async ({
  page,
  customer,
  request,
  problems,
}) => {
  const newPassword = `yeni-${customer.password}`;

  await page.goto('/giris');
  await page.getByRole('link', { name: 'Şifremi unuttum' }).click();
  // Until the page has changed, the field with this label is still the one of the sign-in form.
  await expect(page.getByRole('heading', { level: 1, name: 'Şifreni mi unuttun?' })).toBeVisible();
  await page.getByLabel('E-posta', { exact: true }).fill(customer.email);
  await page.getByRole('button', { name: 'Sıfırlama bağlantısı gönder' }).click();
  await expect(page.getByRole('heading', { name: 'Gelen kutunu kontrol et' })).toBeVisible();

  const mail = await mailText(request, customer.email, 'Şifre sıfırlama isteği');
  await page.goto(linkIn(mail, '/sifre-sifirla'));
  await page.getByLabel('Yeni şifre', { exact: true }).fill(newPassword);
  await page.getByLabel('Yeni şifreyi tekrar gir').fill(newPassword);
  await page.getByRole('button', { name: 'Şifreyi kaydet ve girişe dön' }).click();
  await expect(page.getByText('Şifren güncellendi.')).toBeVisible();

  problems.expectFailure(401, '/api/v1/auth/login');
  await page.getByLabel('E-posta', { exact: true }).fill(customer.email);
  await page.getByLabel('Şifre', { exact: true }).fill(customer.password);
  await page.getByRole('button', { name: 'Giriş yap' }).click();
  await expect(page.getByText('E-posta veya şifre hatalı.')).toBeVisible();

  await page.getByLabel('Şifre', { exact: true }).fill(newPassword);
  await page.getByRole('button', { name: 'Giriş yap' }).click();
  await expect(page.getByRole('banner').getByRole('link', { name: 'Hesabım' })).toBeVisible();
});

test('a customer cannot open the admin panel', async ({ customerPage: page }) => {
  await page.goto('/admin');

  await expect(page.getByRole('heading', { level: 1, name: 'Erişim yok' })).toBeVisible();
  await expect(page.getByRole('navigation', { name: 'Yönetim menüsü' })).toBeHidden();
});

test('a guest signs in and lands on the page they asked for', async ({ page, customer }) => {
  await page.goto('/hesabim/adresler');

  await expect(page.getByRole('heading', { level: 1, name: 'Giriş yap' })).toBeVisible();
  await page.getByLabel('E-posta', { exact: true }).fill(customer.email);
  await page.getByLabel('Şifre', { exact: true }).fill(customer.password);
  await page.getByRole('button', { name: 'Giriş yap' }).click();

  await expect(page).toHaveURL('/hesabim/adresler');
  await expect(page.getByRole('heading', { name: 'Adreslerim' })).toBeVisible();
});
