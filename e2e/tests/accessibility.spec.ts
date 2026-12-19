import type { Page } from '@playwright/test';
import { createProduct } from '../support/api.ts';
import { expectAccessible } from '../support/axe.ts';
import { expect, test } from '../support/fixtures.ts';
import {
  CARDS,
  expectOrderStatus,
  expectPaid,
  payWith,
  placeOrder,
  placePaidOrder,
} from '../support/shop.ts';

/*
 * An axe scan of every kind of page (spec F6 §6.4). What a scan cannot see, the keyboard and the focus, is in
 * keyboard.spec.ts.
 */

type Visit = [path: string, heading: string | RegExp];

async function expectAllAccessible(page: Page, visits: Visit[]): Promise<void> {
  for (const [path, heading] of visits) {
    await test.step(path, async () => {
      await page.goto(path);
      await expect(page.getByRole('heading', { name: heading }).first()).toBeVisible();
      await expectAccessible(page, path);
    });
  }
}

test('the shop', { tag: '@phone' }, async ({ page, request, problems }) => {
  test.slow();
  const product = await createProduct(request, { stock: 5 });
  problems.expectFailure(404, '/api/v1/products/boyle-bir-urun-yok');

  await expectAllAccessible(page, [
    ['/', /./],
    ['/kategori/bal', 'Bal'],
    ['/arama?q=bal', 'Arama sonuçları'],
    ['/arama?q=bulunmayan', 'Arama sonuçları'],
    ['/urun/kestane-bali', 'Kestane Balı'],
    ['/sepet', 'Sepetim'],
    ['/giris', 'Giriş yap'],
    ['/kayit', /./],
    ['/sifremi-unuttum', 'Şifreni mi unuttun?'],
    ['/sifre-sifirla?token=x', /./],
    ['/eposta-dogrula?token=x', /./],
    ['/urun/boyle-bir-urun-yok', 'Sayfa bulunamadı'],
    ['/boyle-bir-sayfa-yok', 'Sayfa bulunamadı'],
  ]);

  await test.step('the cart', async () => {
    await page.goto(`/urun/${product.slug}`);
    await page.getByRole('button', { name: 'Sepete ekle', exact: true }).click();
    const drawer = page.getByRole('dialog', { name: 'Sepetim' });
    await expect(drawer.getByText(product.name)).toBeVisible();
    await expectAccessible(page, 'the cart drawer');
    await drawer.getByRole('link', { name: 'Sepete git' }).click();
    await expect(page.getByRole('heading', { level: 1, name: 'Sepetim' })).toBeVisible();
    await expect(page.getByRole('main').getByText(product.name)).toBeVisible();
    await expectAccessible(page, 'the cart');
  });

  await test.step('forms with mistakes', async () => {
    await page.goto('/giris');
    await page.getByRole('button', { name: 'Giriş yap' }).click();
    await expect(page.getByLabel('E-posta', { exact: true })).toHaveAttribute(
      'aria-invalid',
      'true',
    );
    await expectAccessible(page, 'the sign-in form with mistakes');
    await page.goto('/kayit');
    await page.getByRole('button', { name: 'Hesap oluştur' }).click();
    await expect(page.getByLabel('E-posta', { exact: true })).toHaveAttribute(
      'aria-invalid',
      'true',
    );
    await expectAccessible(page, 'the registration form with mistakes');
  });
});

test('the menu and the filters of a narrow screen', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 800 });
  await page.goto('/');
  await page.getByRole('button', { name: 'Menüyü aç' }).click();
  await expect(page.getByRole('dialog').getByRole('link', { name: 'Polen' })).toBeVisible();
  await expectAccessible(page, 'the mobile menu');
  await page.goto('/kategori/bal');
  await page.getByRole('button', { name: 'Filtrele' }).click();
  await expect(page.getByRole('dialog', { name: 'Filtreler' })).toBeVisible();
  await expectAccessible(page, 'the filters on a narrow screen');
});

test('the information pages', async ({ page }) => {
  await expectAllAccessible(page, [
    ['/hakkimizda', 'Hakkımızda'],
    ['/sss', 'Sık sorulan sorular'],
    ['/iletisim', 'İletişim'],
    ['/iade-kosullari', /./],
    ['/kvkk', /./],
    ['/mesafeli-satis', /./],
  ]);
});

test('the address step', { tag: '@phone' }, async ({ customerPage: page, request }) => {
  const product = await createProduct(request, { stock: 5 });
  await page.goto(`/urun/${product.slug}`);
  await page.getByRole('button', { name: 'Sepete ekle', exact: true }).click();
  await expect(page.getByRole('dialog', { name: 'Sepetim' }).getByText(product.name)).toBeVisible();

  await page.goto('/odeme/adres');
  await expect(page.getByLabel('Adres başlığı')).toBeVisible();
  await page.getByRole('button', { name: 'Adresi kaydet ve kullan' }).click();
  await expect(page.getByLabel('Adres başlığı')).toHaveAttribute('aria-invalid', 'true');
  await expectAccessible(page, 'the address step with mistakes');
});

test('the payment', async ({ customerPage: page, request }) => {
  test.slow();
  const product = await createProduct(request, { stock: 5 });
  const number = await placeOrder(page, product, (step) => expectAccessible(page, step));
  await expectAccessible(page, 'the card step');
  await page.getByRole('button', { name: /^Öde · / }).click();
  await expect(page.getByLabel('Kart numarası')).toHaveAttribute('aria-invalid', 'true');
  await expectAccessible(page, 'the card step with mistakes');

  await payWith(page, CARDS.insufficientFunds);
  await expect(page.getByRole('heading', { level: 1, name: /tekrar dene/ })).toBeVisible();
  await expectAccessible(page, 'a refused payment');

  await expectOrderStatus(page, number, 'Ödeme bekliyor');
  await expectAccessible(page, 'an unpaid order');
  await page.getByRole('link', { name: 'Ödemeyi tamamla' }).click();
  await payWith(page, CARDS.good);
  await expectPaid(page);
  await expectAccessible(page, 'a successful payment');

  await expectAllAccessible(page, [
    ['/hesabim', 'Hesabım'],
    ['/hesabim/adresler', 'Adreslerim'],
    ['/hesabim/adresler/yeni', /adres/i],
    ['/hesabim/guvenlik', /./],
    ['/hesabim/favoriler', /Favori/],
    ['/hesabim/siparisler', 'Siparişlerim'],
    [`/hesabim/siparisler/${number}`, `Sipariş #${number}`],
  ]);

  await page.goto('/hesabim/adresler');
  await page.getByRole('link', { name: /Düzenle/ }).click();
  await expect(page.getByLabel('Adres başlığı')).toHaveValue('Ev');
  await expectAccessible(page, 'the form of an address');
  await page.goto('/hesabim/adresler');
  await page.getByRole('link', { name: /^Adresi sil/ }).click();
  await expect(page).toHaveURL(/\/sil$/);
  await expect(page.getByRole('heading', { level: 2 })).toBeVisible();
  await expectAccessible(page, 'the removal of an address');
});

test('the admin panel', async ({ customerPage: page, adminPage: admin, request }) => {
  test.slow();
  const product = await createProduct(request, { stock: 5 });
  const number = await placePaidOrder(page, product);

  await expectAllAccessible(admin, [
    ['/admin', /./],
    ['/admin/siparisler', 'Siparişler'],
    [`/admin/siparisler/${number}`, new RegExp(number)],
    ['/admin/urunler', 'Ürünler'],
    ['/admin/urunler/yeni', 'Yeni ürün'],
    ['/admin/kategoriler', 'Kategoriler'],
    ['/admin/uyeler', /./],
    ['/admin/islem-kayitlari', /./],
    ['/admin/ayarlar', /./],
  ]);

  await test.step('dialogs', async () => {
    await admin.goto(`/admin/siparisler/${number}`);
    await admin.getByRole('button', { name: 'Siparişi iptal et' }).click();
    const dialog = admin.getByRole('dialog', { name: 'Siparişi iptal et' });
    await dialog.getByRole('button', { name: 'İptal et ve parayı iade et' }).click();
    await expect(dialog.getByLabel('Neden')).toHaveAttribute('aria-invalid', 'true');
    await expectAccessible(admin, 'the dialog to cancel an order, with a mistake');
    await admin.goto('/admin/kategoriler');
    await admin.getByRole('button', { name: 'Yeni kategori' }).click();
    await expect(admin.getByRole('dialog')).toBeVisible();
    await expectAccessible(admin, 'the dialog of a category');
  });

  await test.step('the tabs of a product', async () => {
    await admin.goto(`/admin/urunler/${product.id}`);
    for (const tab of await admin.getByRole('tab').all()) {
      await tab.click();
      await expectAccessible(admin, `a product, ${await tab.textContent()}`);
    }
  });
});
