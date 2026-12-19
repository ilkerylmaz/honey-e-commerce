import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it, onTestFinished, vi } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import type {
  AdminProductResponse,
  ProductActiveRequest,
  ProductCreateRequest,
} from '@/shared/api/generated/model';
import { server } from '@/test/server';
import {
  ADMIN_API,
  categoriesApi,
  category,
  fill,
  image,
  product,
  renderAdminCatalog,
  variant,
} from '../test-utils';

// The route loads this page lazily; importing it here transforms it before the tests start.
import './ProductFormPage';

const form = trAdmin.adminCatalog.productForm;
const variantText = trAdmin.adminCatalog.variants;
const imageText = trAdmin.adminCatalog.images;

/**
 * A backend that keeps the product it was given: POST creates it, GET reads it, the upload adds
 * the image, PATCH .../active publishes it with the version check. The upload is answered at
 * `fetch`, because MSW cannot read jsdom's multipart bodies (see ProductImages.test.tsx).
 */
function fakeBackend() {
  let stored: AdminProductResponse | undefined;
  const created: ProductCreateRequest[] = [];
  const uploads: FormData[] = [];
  const activations: ProductActiveRequest[] = [];
  server.use(
    http.post(`${ADMIN_API}/products`, async ({ request }) => {
      const body = (await request.json()) as ProductCreateRequest;
      created.push(body);
      stored = product({
        id: 'p9',
        isActive: false,
        version: 0,
        images: [],
        // The fixture's texts are "Kestane Balı" / kestane-bali, the ones the test types.
        variants: (body.variants ?? []).map((v, index) =>
          variant({
            id: `v${index + 1}`,
            sku: v.sku,
            weightGrams: v.weightGrams ?? null,
            packaging: v.packaging ?? null,
            price: v.price,
            stockQuantity: v.stockQuantity ?? 0,
            sortOrder: v.sortOrder ?? index,
            version: 0,
          }),
        ),
      });
      return HttpResponse.json(stored, { status: 201 });
    }),
    http.get(`${ADMIN_API}/products/p9`, () => HttpResponse.json(stored)),
    http.patch(`${ADMIN_API}/products/p9/active`, async ({ request }) => {
      const body = (await request.json()) as ProductActiveRequest;
      activations.push(body);
      if (!stored || body.version !== stored.version) {
        return HttpResponse.json(
          { status: 409, code: 'CONCURRENT_MODIFICATION' },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        );
      }
      stored = { ...stored, isActive: body.isActive, version: stored.version + 1 };
      return HttpResponse.json(stored);
    }),
  );
  const original = globalThis.fetch;
  const spy = vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
    const url = input instanceof Request ? input.url : String(input);
    if (init?.method === 'POST' && url === `${ADMIN_API}/products/p9/images` && stored) {
      if (init.body instanceof FormData) {
        uploads.push(init.body);
      }
      // Images do not change the product's version (backend: imageWritesLeaveTheProductVersionAlone).
      const added = image({
        id: 'i9',
        url: '/media/products/p9/i9.jpg',
        altText: 'Kavanoz',
        sortOrder: stored.images.length,
      });
      stored = { ...stored, images: [...stored.images, added] };
      return Promise.resolve(
        new Response(JSON.stringify(added), {
          status: 201,
          headers: { 'Content-Type': 'application/json' },
        }),
      );
    }
    return original(input, init);
  });
  onTestFinished(() => spy.mockRestore());
  return { created, uploads, activations, current: () => stored };
}

describe('Admin product flow (spec F2 §10 criterion 28)', () => {
  it('adds a product with 3 variants, uploads an image and publishes it', async () => {
    const user = userEvent.setup({ applyAccept: false });
    const backend = fakeBackend();
    categoriesApi([category()]);
    const { router } = renderAdminCatalog('/admin/urunler/yeni');
    await screen.findByRole('option', { name: 'Bal' });

    // General tab.
    await fill(user, screen.getByRole('textbox', { name: form.name }), 'Kestane Balı');
    await user.selectOptions(screen.getByRole('combobox', { name: form.category }), 'c1');
    await user.selectOptions(screen.getByRole('combobox', { name: form.type }), 'HONEY');

    // Three variants.
    await user.click(screen.getByRole('tab', { name: form.tabs.variants }));
    for (let i = 0; i < 3; i++) {
      await user.click(screen.getByRole('button', { name: variantText.add }));
    }
    const rows = screen.getAllByRole('group');
    expect(rows).toHaveLength(3);
    const sizes = [
      ['BAL-KST-250', '250', 'GLASS', '349,90'],
      ['BAL-KST-500', '500', 'GLASS', '599,90'],
      ['BAL-KST-1000', '1000', 'TIN', '1100'],
    ] as const;
    for (const [index, [sku, weight, packaging, price]] of sizes.entries()) {
      const row = within(rows[index]!);
      await fill(user, row.getByRole('textbox', { name: variantText.sku }), sku);
      await fill(user, row.getByRole('textbox', { name: variantText.weightGrams }), weight);
      await user.selectOptions(
        row.getByRole('combobox', { name: variantText.packaging }),
        packaging,
      );
      await fill(user, row.getByRole('textbox', { name: variantText.price }), price);
    }
    await user.click(screen.getByRole('button', { name: form.submitCreate }));

    // Saved and opened on its images tab.
    await waitFor(() => expect(router.state.location.pathname).toBe('/admin/urunler/p9'));
    expect(backend.created).toHaveLength(1);
    expect(
      backend.created[0]?.variants?.map((v) => [v.sku, v.weightGrams, v.packaging, v.price]),
    ).toEqual([
      ['BAL-KST-250', 250, 'GLASS', '349.90'],
      ['BAL-KST-500', 500, 'GLASS', '599.90'],
      ['BAL-KST-1000', 1000, 'TIN', '1100.00'],
    ]);
    expect(backend.created[0]?.translations.tr).toMatchObject({
      slug: 'kestane-bali',
      name: 'Kestane Balı',
    });
    expect(await screen.findByText(trAdmin.adminCatalog.productEdit.created)).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: form.tabs.images })).toHaveAttribute(
      'aria-selected',
      'true',
    );

    // One image.
    await user.upload(
      screen.getByLabelText(imageText.file),
      new File(['jpg'], 'kavanoz.jpg', { type: 'image/jpeg' }),
    );
    await fill(user, screen.getAllByRole('textbox', { name: imageText.altText })[0]!, 'Kavanoz');
    await user.click(screen.getByRole('button', { name: imageText.upload }));
    expect(await screen.findByText(imageText.uploaded)).toBeInTheDocument();
    expect(backend.uploads).toHaveLength(1);
    expect(backend.uploads[0]?.get('altText')).toBe('Kavanoz');
    expect(screen.getByRole('img', { name: 'Kavanoz' })).toBeInTheDocument();

    // Publish with the version the product was read with.
    const active = screen.getByRole('switch', { name: trAdmin.adminCatalog.productEdit.active });
    expect(active).not.toBeChecked();
    await user.click(active);

    expect(await screen.findByText(trAdmin.adminCatalog.productEdit.activated)).toBeInTheDocument();
    expect(active).toBeChecked();
    expect(backend.activations).toEqual([{ isActive: true, version: 0 }]);
    expect(backend.current()?.isActive).toBe(true);
    expect(backend.current()?.images).toHaveLength(1);
    expect(backend.current()?.variants).toHaveLength(3);
  });
});
