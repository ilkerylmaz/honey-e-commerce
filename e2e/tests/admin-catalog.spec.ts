import { join } from 'node:path';
import { unique } from '../support/api.ts';
import { FRONTEND_DIR } from '../support/env.ts';
import { expect, test } from '../support/fixtures.ts';

const PHOTO = join(FRONTEND_DIR, 'src/assets/brand/category-honey-460.webp');

test('a product the admin adds appears in the shop', async ({ adminPage: admin, page }) => {
  const id = unique();
  const name = `Yeni kavanoz ${id}`;
  const form = (tab: string) => admin.getByRole('tab', { name: tab }).click();

  await test.step('fill in the product and its variant', async () => {
    await admin.goto('/admin/urunler');
    await admin.getByRole('link', { name: 'Yeni ürün' }).click();
    // Until the page has changed, the first label also matches the search field of the list.
    await expect(admin.getByRole('heading', { level: 1, name: 'Yeni ürün' })).toBeVisible();
    await admin.getByLabel('Ürün adı').fill(name);
    await admin.getByLabel('Kategori').selectOption('Bal');
    await admin.getByLabel('Ürün tipi').selectOption('Bal');
    await admin.getByLabel('KDV oranı').selectOption('%1');
    await form('Varyantlar');
    const variant = admin.getByRole('group', { name: 'Varyant 1' });
    await admin.getByRole('button', { name: 'Varyant ekle' }).click();
    await variant.getByLabel('SKU').fill(`E2E-${id.toUpperCase()}`);
    await variant.getByLabel('Ağırlık (g)').fill('450');
    await variant.getByLabel('Ambalaj').selectOption('Cam');
    await variant.getByLabel('Fiyat (₺, KDV dahil)').fill('349,90');
    await variant.getByLabel('Stok', { exact: true }).fill('7');
    await admin.getByRole('button', { name: 'Ürünü kaydet' }).click();
    await expect(admin.getByText('Ürün kaydedildi.')).toBeVisible();
  });

  await test.step('upload a photo and publish', async () => {
    await form('Görseller');
    await admin.getByLabel('Görsel dosyası').setInputFiles(PHOTO);
    await admin.getByLabel('Alternatif metin').fill('Cam kavanozda bal');
    await admin.getByRole('button', { name: 'Görseli yükle' }).click();
    await expect(admin.getByText('Görsel yüklendi.')).toBeVisible();
    await admin.getByRole('switch', { name: 'Yayında' }).click();
    await expect(admin.getByText('Ürün yayına alındı.')).toBeVisible();
  });

  await test.step('a guest finds it', async () => {
    await page.goto(`/arama?q=${id}`);
    await page.getByRole('link', { name }).first().click();
    await expect(page.getByRole('heading', { level: 1, name })).toBeVisible();
    await expect(page.getByText('₺349,90').first()).toBeVisible();
    const photo = page.getByRole('img', { name: 'Cam kavanozda bal' }).first();
    // Really there, not just an <img> with a broken address.
    await expect(photo).toHaveJSProperty('naturalWidth', 460);
    await expect(page.getByRole('button', { name: 'Sepete ekle', exact: true })).toBeEnabled();
  });
});
