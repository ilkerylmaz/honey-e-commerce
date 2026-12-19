import { createProduct, stockOf } from '../support/api.ts';
import { expect, test } from '../support/fixtures.ts';
import { expectOrderStatus, placePaidOrder } from '../support/shop.ts';

test('the customer sees the shipment the admin enters', async ({
  customerPage: page,
  adminPage: admin,
  request,
}) => {
  const product = await createProduct(request, { stock: 5 });
  const number = await placePaidOrder(page, product);

  await admin.goto(`/admin/siparisler/${number}`);
  await admin.getByRole('button', { name: 'Hazırlanıyor yap' }).click();
  await admin.getByRole('alertdialog').getByRole('button', { name: 'Hazırlanıyor yap' }).click();
  await expect(admin.getByText('Sipariş hazırlanıyor.', { exact: true })).toBeVisible();
  await admin.getByRole('button', { name: 'Kargoya ver' }).click();
  const dialog = admin.getByRole('dialog', { name: 'Kargoya ver' });
  await dialog.getByLabel('Kargo firması').fill('Yurtiçi Kargo');
  await dialog.getByLabel('Takip numarası').fill('YK-4815162342');
  await dialog.getByRole('button', { name: 'Kargoya ver' }).click();
  await expect(admin.getByText(/^Sipariş kargoya verildi\./)).toBeVisible();

  await expectOrderStatus(page, number, 'Kargoya verildi');
  await expect(page.getByText('Kargo firması: Yurtiçi Kargo')).toBeVisible();
  await expect(page.getByText('Takip numarası: YK-4815162342')).toBeVisible();
});

test('a paid order the admin cancels is refunded and back in stock', async ({
  customerPage: page,
  adminPage: admin,
  request,
}) => {
  const product = await createProduct(request, { stock: 5 });
  const number = await placePaidOrder(page, product);
  expect(await stockOf(request, product)).toBe(4);

  await admin.goto(`/admin/siparisler/${number}`);
  await admin.getByRole('button', { name: 'Siparişi iptal et' }).click();
  const dialog = admin.getByRole('dialog', { name: 'Siparişi iptal et' });
  await dialog.getByLabel('Neden').fill('Müşteri telefonla vazgeçti');
  await dialog.getByRole('button', { name: 'İptal et ve parayı iade et' }).click();
  await expect(admin.getByText(/^Sipariş iptal edildi\. İade edilen:/)).toBeVisible();

  expect(await stockOf(request, product)).toBe(5);
  await expectOrderStatus(page, number, 'İptal edildi');
  await expect(page.getByText(/kartına iade edildi/)).toBeVisible();

  await admin.getByRole('link', { name: 'İşlem geçmişi' }).click();
  const entry = admin.getByRole('listitem').filter({ hasText: 'Sipariş iptal edildi' });
  await expect(entry).toContainText(`#${number}`);
});
