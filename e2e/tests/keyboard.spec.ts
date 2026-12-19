import type { Locator, Page } from '@playwright/test';
import { createProduct } from '../support/api.ts';
import { expect, test } from '../support/fixtures.ts';
import { BANK_CODE, CARDS, expectPaid, placePaidOrder } from '../support/shop.ts';

/*
 * What an axe scan cannot see (spec F6 §6.4): the keyboard is enough for everything, and the focus is always somewhere
 * sensible. No test here uses the mouse.
 */

/** Goes on with Tab until the element has the focus, as somebody without a mouse has to. */
async function tabTo(page: Page, target: Locator): Promise<void> {
  await expect(target).toBeVisible();
  await expect(async () => {
    await page.keyboard.press('Tab');
    await expect(target).toBeFocused({ timeout: 50 });
  }).toPass({ intervals: [0], timeout: 20_000 });
}

async function press(page: Page, target: Locator, key = 'Enter'): Promise<void> {
  await tabTo(page, target);
  await page.keyboard.press(key);
}

async function type(page: Page, label: string, text: string): Promise<void> {
  await tabTo(page, page.getByLabel(label, { exact: true }));
  await page.keyboard.type(text);
}

/** With the arrow: Playwright cannot press the key of a letter that the US layout lacks, such as İ. */
async function choose(page: Page, label: string, option: string): Promise<void> {
  const select = page.getByLabel(label, { exact: true });
  await expect(select.getByRole('option', { name: option, exact: true })).toBeAttached();
  await tabTo(page, select);
  await expect(async () => {
    await page.keyboard.press('ArrowDown');
    await expect(
      select.getByRole('option', { name: option, exact: true, selected: true }),
    ).toBeAttached({ timeout: 50 });
  }).toPass({ intervals: [0], timeout: 20_000 });
}

// eslint-disable-next-line playwright/no-raw-locators -- whatever has the focus, whichever role
const focused = (page: Page) => page.locator(':focus');

const title = (page: Page, name: string) => page.getByRole('heading', { level: 1, name });

test('an order from the product page to the receipt without a mouse', async ({
  customerPage: page,
  request,
}) => {
  test.slow();
  const product = await createProduct(request, { stock: 5 });

  await page.goto(`/arama?q=${product.name.split(' ').at(-1)}`);
  await press(page, page.getByRole('main').getByRole('link', { name: product.name }).first());
  await expect(title(page, product.name)).toBeVisible();

  await press(page, page.getByRole('button', { name: 'Sepete ekle', exact: true }));
  const drawer = page.getByRole('dialog', { name: 'Sepetim' });
  await press(page, drawer.getByRole('link', { name: 'Sepete git' }));
  await expect(title(page, 'Sepetim')).toBeFocused();

  await press(page, page.getByRole('link', { name: 'Ödemeye geç' }));
  await expect(title(page, 'Teslimat bilgileri')).toBeFocused();
  await type(page, 'Adres başlığı', 'Ev');
  await type(page, 'Alıcı adı ve soyadı', 'Deniz Kaya');
  await choose(page, 'İl', 'İstanbul');
  await choose(page, 'İlçe', 'Kadıköy');
  await type(page, 'Telefon', '05321234567');
  await type(page, 'Açık adres', 'Moda Caddesi No: 1 Daire: 2');
  await press(page, page.getByRole('button', { name: 'Adresi kaydet ve kullan' }));

  await press(page, page.getByRole('link', { name: 'Özete devam et' }));
  await expect(title(page, 'Siparişini kontrol et')).toBeFocused();
  await press(page, page.getByRole('checkbox', { name: /Ön bilgilendirme formunu/ }), 'Space');
  await press(page, page.getByRole('checkbox', { name: /Mesafeli satış sözleşmesini/ }), 'Space');
  await press(page, page.getByRole('button', { name: 'Siparişi onayla' }));

  await expect(title(page, 'Kartla öde')).toBeFocused();
  await type(page, 'Kart üzerindeki ad soyad', 'DENIZ KAYA');
  await type(page, 'Kart numarası', CARDS.good);
  await type(page, 'Son kullanma', '1230');
  await type(page, 'CVC', '123');
  await press(page, page.getByRole('button', { name: /^Öde · / }));
  await type(page, 'SMS kodu', BANK_CODE);
  await press(page, page.getByRole('button', { name: 'Onayla' }));

  await expectPaid(page);
});

test('the cart drawer keeps the focus and gives it back', async ({ page, request }) => {
  const product = await createProduct(request, { stock: 5 });
  await page.goto(`/urun/${product.slug}`);
  const add = page.getByRole('button', { name: 'Sepete ekle', exact: true });

  await press(page, add);
  const drawer = page.getByRole('dialog', { name: 'Sepetim' });
  await expect(drawer.getByText(product.name)).toBeVisible();
  for (let i = 0; i < 12; i += 1) {
    await page.keyboard.press('Tab');
    await expect(
      drawer.getByRole('button').or(drawer.getByRole('link')).and(focused(page)),
    ).toHaveCount(1);
  }
  await page.keyboard.press('Escape');
  await expect(drawer).toBeHidden();
  await expect(add).toBeFocused();
});

test('the mobile menu hands the focus to the page it opens', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 800 });
  await page.goto('/');
  const open = page.getByRole('button', { name: 'Menüyü aç' });

  await press(page, open);
  await page.keyboard.press('Escape');
  await expect(open).toBeFocused();

  await page.keyboard.press('Enter');
  await press(page, page.getByRole('dialog').getByRole('link', { name: 'Bal', exact: true }));
  await expect(page.getByRole('dialog')).toBeHidden();
  await expect(title(page, 'Bal')).toBeFocused();
  await expect(page).toHaveTitle(/^Bal · /);
});

test('every change of page moves the focus and the title', async ({ customerPage: page }) => {
  await page.goto('/hesabim');
  await expect(page.getByRole('heading', { level: 2 }).first()).toBeVisible();
  // A page that has just been loaded starts at the top, as everywhere.
  await expect(page.getByRole('heading').and(focused(page))).toHaveCount(0);

  await press(page, page.getByRole('link', { name: 'Adreslerim' }));
  await expect(page.getByRole('heading', { level: 2, name: 'Adreslerim' })).toBeFocused();
  await expect(page).toHaveTitle(/^Adreslerim · /);

  await press(page, page.getByRole('contentinfo').getByRole('link', { name: 'İletişim' }));
  await expect(title(page, 'İletişim')).toBeFocused();
  await expect(page).toHaveTitle(/^İletişim · /);

  await page.goBack();
  await expect(page.getByRole('heading', { level: 2, name: 'Adreslerim' })).toBeFocused();
});

test('the admin’s dialogs give the focus back', async ({
  customerPage: page,
  adminPage: admin,
  request,
}) => {
  const product = await createProduct(request, { stock: 5 });
  const number = await placePaidOrder(page, product);
  await admin.goto(`/admin/siparisler/${number}`);
  const cancel = admin.getByRole('button', { name: 'Siparişi iptal et' });
  const prepare = admin.getByRole('button', { name: 'Hazırlanıyor yap' });

  await press(admin, cancel);
  await expect(admin.getByRole('dialog', { name: 'Siparişi iptal et' })).toBeVisible();
  await admin.keyboard.press('Escape');
  await expect(cancel).toBeFocused();

  await press(admin, prepare);
  await press(
    admin,
    admin.getByRole('alertdialog').getByRole('button', { name: 'Hazırlanıyor yap' }),
  );
  await expect(admin.getByText('Sipariş hazırlanıyor.', { exact: true })).toBeVisible();
  // Its button is gone.
  await expect(prepare).toBeHidden();
  await expect(title(admin, `#${number}`)).toBeFocused();
});
