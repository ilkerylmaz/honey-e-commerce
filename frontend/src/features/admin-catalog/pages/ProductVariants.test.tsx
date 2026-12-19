import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import { getAdminGetProductQueryKey } from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import type {
  AdminProductResponse,
  AdminVariantResponse,
  StockUpdateRequest,
  VariantCreateRequest,
  VariantUpdateRequest,
} from '@/shared/api/generated/model';
import { problem } from '@/test/auth';
import { server } from '@/test/server';
import {
  ADMIN_API,
  categoriesApi,
  product,
  productApi,
  fill,
  renderAdminCatalog,
  validationFailed,
  variant,
} from '../test-utils';

// The route loads this page lazily; importing it here transforms it before the tests start, so
// the first test does not spend its time budget on that.
import './ProductFormPage';

const text = trAdmin.adminCatalog.variants;

/** Opens a saved product on its variants tab. */
async function openVariants(value: AdminProductResponse) {
  const user = userEvent.setup();
  categoriesApi();
  productApi(value);
  renderAdminCatalog(`/admin/urunler/${value.id}`);
  await user.click(
    await screen.findByRole('tab', { name: trAdmin.adminCatalog.productForm.tabs.variants }),
  );
  return user;
}

const row = (label: string) => screen.getByRole('article', { name: label });
const box = (container: HTMLElement, name: string) =>
  within(container).getByRole('textbox', { name });

/** PUT /variants/{id} and /stock answer like the backend: the saved values and version + 1. */
function variantApi(start: AdminVariantResponse) {
  const calls = { update: [] as VariantUpdateRequest[], stock: [] as StockUpdateRequest[] };
  let current = start;
  server.use(
    http.put(`${ADMIN_API}/variants/${start.id}`, async ({ request }) => {
      const body = (await request.json()) as VariantUpdateRequest;
      calls.update.push(body);
      current = { ...current, ...body, version: body.version + 1 };
      return HttpResponse.json(current);
    }),
    http.put(`${ADMIN_API}/variants/${start.id}/stock`, async ({ request }) => {
      const body = (await request.json()) as StockUpdateRequest;
      calls.stock.push(body);
      current = { ...current, stockQuantity: body.quantity, version: body.version + 1 };
      return HttpResponse.json(current);
    }),
  );
  return calls;
}

describe('ProductFormPage: variants of a saved product', () => {
  it('sends every update with the version the previous answer returned', async () => {
    const calls = variantApi(variant({ version: 3 }));
    const user = await openVariants(product());
    const glass = row('250 g · Cam');

    await user.clear(box(glass, text.stockQuantity));
    await fill(user, box(glass, text.stockQuantity), '40');
    await user.click(within(glass).getByRole('button', { name: text.stockSave }));
    expect(await within(glass).findByText('Stok 40 adet olarak güncellendi.')).toBeInTheDocument();

    await user.clear(box(glass, text.stockQuantity));
    await fill(user, box(glass, text.stockQuantity), '41');
    await user.click(within(glass).getByRole('button', { name: text.stockSave }));
    expect(await within(glass).findByText('Stok 41 adet olarak güncellendi.')).toBeInTheDocument();

    await user.clear(box(glass, text.price));
    await fill(user, box(glass, text.price), '359,90');
    await user.click(within(glass).getByRole('button', { name: text.save }));
    expect(await within(glass).findByText(text.saved)).toBeInTheDocument();

    expect(calls.stock).toEqual([
      { quantity: 40, version: 3 },
      { quantity: 41, version: 4 },
    ]);
    expect(calls.update).toEqual([
      {
        sku: 'BAL-KST-250',
        weightGrams: 250,
        packaging: 'GLASS',
        price: '359.90',
        lowStockThreshold: 5,
        isActive: true,
        sortOrder: 0,
        version: 5,
      },
    ]);
  });

  it('fills fields the backend sends as null with nothing and saves the variant', async () => {
    const liquid = variant({
      sku: 'PRP-DML-500',
      weightGrams: null,
      volumeMl: 500,
      packaging: null,
      compareAtPrice: null,
    });
    const calls = variantApi(liquid);
    const user = await openVariants(product({ variants: [liquid] }));
    const card = row('500 ml');

    expect(box(card, text.weightGrams)).toHaveValue('');
    expect(box(card, text.compareAtPrice)).toHaveValue('');
    expect(within(card).getByRole('combobox', { name: text.packaging })).toHaveValue('');
    expect(within(card).queryByDisplayValue('null')).not.toBeInTheDocument();
    await user.click(within(card).getByRole('button', { name: text.save }));

    expect(await within(card).findByText(text.saved)).toBeInTheDocument();
    expect(calls.update).toEqual([
      {
        sku: 'PRP-DML-500',
        volumeMl: 500,
        price: '349.90',
        lowStockThreshold: 5,
        isActive: true,
        sortOrder: 0,
        version: 3,
      },
    ]);
  });

  it('keeps the version it was filled from when a background read brings a newer one', async () => {
    const calls = { update: [] as VariantUpdateRequest[], stock: [] as StockUpdateRequest[] };
    server.use(
      http.put(`${ADMIN_API}/variants/v1`, async ({ request }) => {
        calls.update.push((await request.json()) as VariantUpdateRequest);
        return problem(409, 'CONCURRENT_MODIFICATION');
      }),
      http.put(`${ADMIN_API}/variants/v1/stock`, async ({ request }) => {
        calls.stock.push((await request.json()) as StockUpdateRequest);
        return problem(409, 'CONCURRENT_MODIFICATION');
      }),
    );
    const user = userEvent.setup();
    categoriesApi();
    productApi(product());
    const { queryClient } = renderAdminCatalog('/admin/urunler/p1');
    await user.click(
      await screen.findByRole('tab', { name: trAdmin.adminCatalog.productForm.tabs.variants }),
    );
    // Another admin changed the variant; a refetch brings their copy into the cache.
    productApi(product({ variants: [variant({ price: '399.90', version: 4 })] }));
    await queryClient.refetchQueries({ queryKey: getAdminGetProductQueryKey('p1') });
    const glass = row('250 g · Cam');

    await user.click(within(glass).getByRole('button', { name: text.stockSave }));
    expect(await within(glass).findByRole('alert')).toHaveTextContent(
      tr.errors.CONCURRENT_MODIFICATION,
    );
    await user.click(within(glass).getByRole('button', { name: text.save }));

    await waitFor(() => expect(calls.update).toHaveLength(1));
    expect(calls.stock).toEqual([{ quantity: 12, version: 3 }]);
    expect(calls.update[0]).toMatchObject({ price: '349.90', version: 3 });
  });

  it('checks the stock and the prices before sending', async () => {
    const calls = variantApi(variant());
    const user = await openVariants(product());
    const glass = row('250 g · Cam');

    await user.clear(box(glass, text.stockQuantity));
    await fill(user, box(glass, text.stockQuantity), '-1');
    await user.click(within(glass).getByRole('button', { name: text.stockSave }));
    expect(await within(glass).findByText(tr.validation.Min)).toBeInTheDocument();

    await fill(user, box(glass, text.compareAtPrice), '300');
    await user.click(within(glass).getByRole('button', { name: text.save }));
    expect(
      await within(glass).findByText(tr.validation.COMPARE_AT_PRICE_NOT_GREATER),
    ).toBeInTheDocument();

    expect(calls).toEqual({ update: [], stock: [] });
  });

  it('warns before the last active variant is deactivated', async () => {
    const calls = variantApi(variant());
    const user = await openVariants(product());
    const glass = row('250 g · Cam');

    await user.click(within(glass).getByRole('switch', { name: text.isActive }));
    await user.click(within(glass).getByRole('button', { name: text.save }));

    const dialog = await screen.findByRole('alertdialog', { name: text.lastActiveTitle });
    expect(dialog).toHaveTextContent(text.lastActiveText);
    await user.click(within(dialog).getByRole('button', { name: trAdmin.adminCatalog.cancel }));
    expect(calls.update).toEqual([]);

    await user.click(within(glass).getByRole('button', { name: text.save }));
    await user.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', {
        name: text.lastActiveConfirm,
      }),
    );

    await waitFor(() => expect(calls.update).toHaveLength(1));
    expect(calls.update[0]).toMatchObject({ isActive: false, version: 3 });
  });

  it('deactivates a variant without asking while another one stays active', async () => {
    const calls = variantApi(variant());
    const user = await openVariants(
      product({
        variants: [
          variant(),
          variant({
            id: 'v2',
            sku: 'BAL-KST-1000',
            weightGrams: 1000,
            packaging: 'TIN',
            sortOrder: 1,
          }),
        ],
      }),
    );
    const glass = row('250 g · Cam');

    await user.click(within(glass).getByRole('switch', { name: text.isActive }));
    await user.click(within(glass).getByRole('button', { name: text.save }));

    await waitFor(() => expect(calls.update).toHaveLength(1));
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  });

  it.each([
    ['SKU_TAKEN', tr.errors.SKU_TAKEN],
    ['VARIANT_DUPLICATE', tr.errors.VARIANT_DUPLICATE],
  ])('shows 409 %s', async (code, message) => {
    server.use(http.put(`${ADMIN_API}/variants/v1`, () => problem(409, code)));
    const user = await openVariants(product());
    const glass = row('250 g · Cam');

    await user.click(within(glass).getByRole('button', { name: text.save }));

    expect(await within(glass).findByText(message)).toBeInTheDocument();
    if (code === 'SKU_TAKEN') {
      expect(box(glass, text.sku)).toHaveAccessibleDescription(`${text.skuHint} ${message}`);
    }
  });

  it('asks for a reload after a conflicting stock update', async () => {
    server.use(
      http.put(`${ADMIN_API}/variants/v1/stock`, () => problem(409, 'CONCURRENT_MODIFICATION')),
    );
    const user = await openVariants(product());
    const glass = row('250 g · Cam');

    await user.click(within(glass).getByRole('button', { name: text.stockSave }));

    const alert = await within(glass).findByRole('alert');
    expect(alert).toHaveTextContent(tr.errors.CONCURRENT_MODIFICATION);
    expect(
      within(alert).getByRole('button', { name: trAdmin.adminCatalog.reload }),
    ).toBeInTheDocument();
  });

  it('adds a variant at the end and maps its field errors', async () => {
    const sent: VariantCreateRequest[] = [];
    server.use(
      http.post(`${ADMIN_API}/products/p1/variants`, async ({ request }) => {
        const body = (await request.json()) as VariantCreateRequest;
        sent.push(body);
        return sent.length === 1
          ? validationFailed([{ field: 'weightGrams', code: 'VARIANT_SIZE_REQUIRED' }])
          : HttpResponse.json(
              variant({
                id: 'v2',
                sku: body.sku,
                weightGrams: 1000,
                packaging: 'TIN',
                sortOrder: 1,
              }),
              { status: 201 },
            );
      }),
    );
    const user = await openVariants(product());
    const add = screen.getByRole('region', { name: text.addTitle });

    await fill(user, box(add, text.sku), 'BAL-KST-1000');
    await fill(user, box(add, text.weightGrams), '1000');
    await user.selectOptions(within(add).getByRole('combobox', { name: text.packaging }), 'TIN');
    await fill(user, box(add, text.price), '1200');
    await user.click(within(add).getByRole('button', { name: text.add }));
    expect(await within(add).findByText(tr.validation.VARIANT_SIZE_REQUIRED)).toBeInTheDocument();

    await user.click(within(add).getByRole('button', { name: text.add }));
    expect(await screen.findByRole('article', { name: '1 kg · Teneke' })).toBeInTheDocument();
    expect(sent[1]).toEqual({
      sku: 'BAL-KST-1000',
      weightGrams: 1000,
      packaging: 'TIN',
      price: '1200.00',
      lowStockThreshold: 5,
      stockQuantity: 0,
      sortOrder: 1,
    });
    expect(box(add, text.sku)).toHaveValue('');
  });
});
