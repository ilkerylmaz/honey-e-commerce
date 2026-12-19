import { fileURLToPath } from 'node:url';
import type { Page } from '@playwright/test';
import { signIn } from '../support/api.ts';
import { expect, test } from '../support/fixtures.ts';

/*
 * Not tests: each one opens a page as a visitor of the sample shop would and takes its picture for the READMEs. The
 * accounts are those of the backend's sample data (SampleAccountsSeeder).
 */

const CUSTOMER = { email: 'deniz@kovan.example', password: 'kovan-ornek-musteri' };
const ADMIN = { email: 'yonetici@kovan.example', password: 'kovan-ornek-yonetici' };

async function picture(page: Page, name: string): Promise<void> {
  await page.waitForLoadState('networkidle');
  // Pictures further down load when they come near the screen; fonts may still be on their way.
  await page.evaluate(async () => {
    await document.fonts.ready;
    const visible = [...document.images].filter(
      (image) => image.getBoundingClientRect().top < window.innerHeight,
    );
    await Promise.all(visible.map((image) => image.decode().catch(() => undefined)));
  });
  await page.screenshot({
    path: fileURLToPath(new URL(`../../docs/images/${name}.jpg`, import.meta.url)),
    type: 'jpeg',
    quality: 90,
    animations: 'disabled',
  });
}

test('storefront', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await picture(page, 'home');

  await page.goto('/kategori/bal');
  await expect(page.getByRole('heading', { level: 1, name: 'Bal' })).toBeVisible();
  await picture(page, 'category');

  await page.goto('/urun/kestane-bali');
  await expect(page.getByRole('heading', { level: 1, name: 'Kestane Balı' })).toBeVisible();
  await picture(page, 'product');

  await page.getByRole('button', { name: 'Sepete ekle', exact: true }).click();
  await expect(page.getByRole('dialog', { name: 'Sepetim' }).getByText('Kestane')).toBeVisible();
  await picture(page, 'cart');
});

test('storefront on a phone', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await picture(page, 'home-phone');
});

test('account', async ({ page }) => {
  await signIn(page.request, CUSTOMER);
  await page.goto('/hesabim/siparisler');
  const shipped = page.getByRole('listitem').filter({ hasText: 'Kargoya verildi' });
  await expect(shipped).toBeVisible();
  await shipped.getByRole('link', { name: /^#KV-/ }).click();
  await expect(page.getByRole('heading', { name: /^Sipariş #KV-/ })).toBeVisible();
  await picture(page, 'order');
});

test('admin panel', async ({ page }) => {
  await signIn(page.request, ADMIN);
  await page.goto('/admin');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await picture(page, 'admin-dashboard');

  await page.goto('/admin/siparisler');
  await page.getByRole('link', { name: /KV-/ }).first().click();
  await expect(page.getByRole('heading', { level: 1, name: /KV-/ })).toBeVisible();
  await picture(page, 'admin-order');
});
