import { expect, type Page } from '@playwright/test';
import type { Product } from './api.ts';

/*
 * The way through the shop that several tests share. Every step ends with something the customer sees: a page must have
 * finished its requests before the test loads the next one, or a session that is just being renewed gets lost.
 */

/** Cards of iyzico's sandbox as the simulated bank knows them; they belong to nobody. */
export const CARDS = {
  good: '5528790000000008',
  insufficientFunds: '4111111111111129',
} as const;

export const BANK_CODE = '283126';

/** From the product page into the cart and on to the checkout. */
async function goToCheckout(page: Page, product: Product): Promise<void> {
  await page.goto(`/urun/${product.slug}`);
  await expect(page.getByRole('heading', { level: 1, name: product.name })).toBeVisible();
  await page.getByRole('button', { name: 'Sepete ekle', exact: true }).click();
  const drawer = page.getByRole('dialog', { name: 'Sepetim' });
  await expect(drawer.getByText(product.name)).toBeVisible();
  await drawer.getByRole('link', { name: 'Sepete git' }).click();
  await page.getByRole('link', { name: 'Ödemeye geç' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Teslimat bilgileri' })).toBeVisible();
}

async function addAddress(page: Page): Promise<void> {
  await page.getByLabel('Adres başlığı').fill('Ev');
  await page.getByLabel('Alıcı adı ve soyadı').fill('Deniz Kaya');
  await page.getByLabel('İl', { exact: true }).selectOption('İstanbul');
  await page.getByLabel('İlçe', { exact: true }).selectOption('Kadıköy');
  await page.getByLabel('Telefon').fill('0532 123 45 67');
  await page.getByLabel('Açık adres').fill('Moda Caddesi No: 1 Daire: 2');
  await page.getByRole('button', { name: 'Adresi kaydet ve kullan' }).click();
}

/**
 * Orders one piece of the product, to a first address, up to the card form.
 *
 * @param onStep called on every step before it is left, with its name
 * @returns the order number
 */
export async function placeOrder(
  page: Page,
  product: Product,
  onStep: (name: string) => Promise<void> = async () => {},
): Promise<string> {
  await goToCheckout(page, product);
  await addAddress(page);
  const toSummary = page.getByRole('link', { name: 'Özete devam et' });
  await expect(toSummary).toBeVisible();
  await onStep('the address step');
  await toSummary.click();
  await expect(page.getByRole('button', { name: 'Siparişi onayla' })).toBeVisible();
  await onStep('the summary step');
  await page.getByRole('checkbox', { name: /Ön bilgilendirme formunu/ }).check();
  await page.getByRole('checkbox', { name: /Mesafeli satış sözleşmesini/ }).check();
  await page.getByRole('button', { name: 'Siparişi onayla' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Kartla öde' })).toBeVisible();
  const number = new URL(page.url()).pathname.split('/').at(-1);
  expect(number).toMatch(/^KV-/);
  return number!;
}

export async function fillInCard(page: Page, card: string): Promise<void> {
  await page.getByLabel('Kart üzerindeki ad soyad').fill('DENIZ KAYA');
  await page.getByLabel('Kart numarası').fill(card);
  await page.getByLabel('Son kullanma').fill('12/30');
  await page.getByLabel('CVC').fill('123');
}

/** Fills in the card form and answers the bank's 3D Secure page; ends on the shop's result page. */
export async function payWith(page: Page, card: string, code = BANK_CODE): Promise<void> {
  await fillInCard(page, card);
  await page.getByRole('button', { name: /^Öde · / }).click();
  await page.getByLabel('SMS kodu').fill(code);
  await page.getByRole('button', { name: 'Onayla' }).click();
  await page.waitForURL(/\/odeme\/sonuc\?/);
}

/** An order that is paid, for the tests about what happens afterwards. */
export async function placePaidOrder(page: Page, product: Product): Promise<string> {
  const number = await placeOrder(page, product);
  await payWith(page, CARDS.good);
  await expectPaid(page);
  return number;
}

export async function expectPaid(page: Page): Promise<void> {
  await expect(
    page.getByRole('heading', { level: 1, name: 'Ödemen alındı, siparişin hazırlanıyor' }),
  ).toBeVisible();
}

/** The customer's own page of an order, with this status. */
export async function expectOrderStatus(page: Page, number: string, status: string): Promise<void> {
  await page.goto('/hesabim/siparisler');
  const order = page.getByRole('listitem').filter({ hasText: `#${number}` });
  await expect(order).toContainText(status);
  await order.getByRole('link', { name: `#${number}`, exact: true }).click();
  await expect(page.getByRole('heading', { name: `Sipariş #${number}` })).toBeVisible();
}
