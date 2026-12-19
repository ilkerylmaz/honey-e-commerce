import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import { getAdminGetProductQueryKey } from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import type {
  AdminProductResponse,
  ProductActiveRequest,
  ProductCreateRequest,
  ProductUpdateRequest,
} from '@/shared/api/generated/model';
import { problem } from '@/test/auth';
import { server } from '@/test/server';
import {
  ADMIN_API,
  categoriesApi,
  category,
  product,
  productApi,
  fill,
  renderAdminCatalog,
  validationFailed,
} from '../test-utils';

// The route loads this page lazily; importing it here transforms it before the tests start, so
// the first test does not spend its time budget on that.
import './ProductFormPage';

const form = trAdmin.adminCatalog.productForm;
const variantText = trAdmin.adminCatalog.variants;

const field = (name: string) => screen.getByRole('textbox', { name });
const select = (name: string) => screen.getByRole('combobox', { name });
const tab = (name: string) => screen.getByRole('tab', { name });
const save = (name = form.submitCreate) => screen.getByRole('button', { name });

async function openNewForm() {
  categoriesApi([
    category(),
    category({ id: 'c2', isActive: false, translations: { tr: { slug: 'eski', name: 'Eski' } } }),
  ]);
  const view = renderAdminCatalog('/admin/urunler/yeni');
  // "Bal" is also a product type; the inactive category shows the categories arrived.
  await screen.findByRole('option', { name: 'Eski (pasif)' });
  return view;
}

async function openEditForm(value: AdminProductResponse = product()) {
  categoriesApi();
  productApi(value);
  const view = renderAdminCatalog(`/admin/urunler/${value.id}`);
  await screen.findByDisplayValue(value.translations.tr?.name ?? '');
  return view;
}

describe('ProductFormPage: new product', () => {
  it('suggests the slug from the name until the admin types one', async () => {
    const user = userEvent.setup();
    await openNewForm();

    expect(
      screen.getByRole('heading', { level: 1, name: trAdmin.adminCatalog.productNew.title }),
    ).toBeInTheDocument();
    await fill(user, field(form.name), 'Çiçek Balı');
    expect(field(form.slug)).toHaveValue('cicek-bali');

    await user.clear(field(form.slug));
    await fill(user, field(form.slug), 'yayla-bali');
    await user.type(field(form.name), ' Özel');
    expect(field(form.slug)).toHaveValue('yayla-bali');

    // Emptying the slug hands it back to the name.
    await user.clear(field(form.slug));
    await user.type(field(form.name), '!');
    expect(field(form.slug)).toHaveValue('cicek-bali-ozel');
  });

  it('prefills the tax rate by type, unless the admin picked one', async () => {
    const user = userEvent.setup();
    await openNewForm();

    expect(screen.getByText(form.taxRateHint)).toBeInTheDocument();
    await user.selectOptions(select(form.type), 'BEESWAX');
    expect(select(form.taxRate)).toHaveValue('');

    await user.selectOptions(select(form.type), 'HONEY');
    expect(select(form.taxRate)).toHaveValue('1');

    await user.selectOptions(select(form.taxRate), '20');
    await user.selectOptions(select(form.type), 'POLLEN');
    expect(select(form.taxRate)).toHaveValue('20');
  });

  it('marks inactive categories and shows type hints on the product details tab', async () => {
    const user = userEvent.setup();
    await openNewForm();

    expect(screen.getByRole('option', { name: 'Eski (pasif)' })).toBeInTheDocument();
    await user.selectOptions(select(form.type), 'HONEY');
    await user.click(tab(form.tabs.details));

    expect(screen.getByText(form.hint.HONEY)).toBeInTheDocument();
    await user.click(tab(form.tabs.images));
    expect(screen.getByText(form.imagesSaveFirst)).toBeInTheDocument();
  });

  it('checks the form before sending and opens the tab with the first error', async () => {
    const user = userEvent.setup();
    let posted = false;
    server.use(
      http.post(`${ADMIN_API}/products`, () => {
        posted = true;
        return HttpResponse.json({});
      }),
    );
    await openNewForm();

    await user.click(save());

    // Name and slug (NotBlank), category, type and tax rate (NotNull) read "Bu alan zorunlu."
    expect(tr.validation.NotBlank).toBe(tr.validation.NotNull);
    expect(await screen.findAllByText(tr.validation.NotBlank)).toHaveLength(5);
    expect(field(form.name)).toHaveAttribute('aria-invalid', 'true');
    expect(select(form.taxRate)).toHaveAttribute('aria-invalid', 'true');

    await fill(user, field(form.name), 'Kestane Balı');
    await user.selectOptions(select(form.category), 'c1');
    await user.selectOptions(select(form.type), 'HONEY');
    await user.click(tab(form.tabs.variants));
    await user.click(screen.getByRole('button', { name: variantText.add }));
    const first = screen.getByRole('group', { name: 'Varyant 1' });
    await fill(user, within(first).getByRole('textbox', { name: variantText.sku }), 'BAL-250');
    await fill(user, within(first).getByRole('textbox', { name: variantText.price }), '100');
    await fill(
      user,
      within(first).getByRole('textbox', { name: variantText.compareAtPrice }),
      '90',
    );
    await user.click(tab(form.tabs.general));
    await user.click(save());

    // The general tab is fine now; the variant is not, so its tab opens.
    expect(await screen.findByText(tr.validation.VARIANT_SIZE_REQUIRED)).toBeInTheDocument();
    expect(tab(form.tabs.variants)).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByText(tr.validation.COMPARE_AT_PRICE_NOT_GREATER)).toBeInTheDocument();
    expect(posted).toBe(false);
  });

  it('creates the product with its variants and opens it', async () => {
    const user = userEvent.setup();
    let sent: ProductCreateRequest | undefined;
    server.use(
      http.post(`${ADMIN_API}/products`, async ({ request }) => {
        sent = (await request.json()) as ProductCreateRequest;
        return HttpResponse.json(product({ id: 'p9' }), { status: 201 });
      }),
    );
    const { router } = await openNewForm();

    await fill(user, field(form.name), 'Kestane Balı');
    await user.selectOptions(select(form.category), 'c1');
    await user.selectOptions(select(form.type), 'HONEY');
    await user.click(screen.getByRole('checkbox', { name: form.featured }));
    await fill(user, field(form.shortDescription), 'Koyu ve hafif acı');
    await user.click(tab(form.tabs.details));
    await fill(user, field(form.originRegion), 'Zonguldak');
    await fill(user, field(form.harvestYear), '2026');
    await user.click(tab(form.tabs.variants));
    await user.click(screen.getByRole('button', { name: variantText.add }));
    await user.click(screen.getByRole('button', { name: variantText.add }));
    const [first, second] = screen.getAllByRole('group');
    await fill(user, within(first!).getByRole('textbox', { name: variantText.sku }), 'BAL-KST-250');
    await fill(user, within(first!).getByRole('textbox', { name: variantText.weightGrams }), '250');
    await user.selectOptions(
      within(first!).getByRole('combobox', { name: variantText.packaging }),
      'GLASS',
    );
    await fill(user, within(first!).getByRole('textbox', { name: variantText.price }), '349,9');
    await user.type(
      within(first!).getByRole('textbox', { name: variantText.compareAtPrice }),
      '399,90',
    );
    await user.clear(within(first!).getByRole('textbox', { name: variantText.stockQuantity }));
    await fill(
      user,
      within(first!).getByRole('textbox', { name: variantText.stockQuantity }),
      '40',
    );
    await user.type(
      within(second!).getByRole('textbox', { name: variantText.sku }),
      'BAL-KST-1000',
    );
    await user.type(
      within(second!).getByRole('textbox', { name: variantText.weightGrams }),
      '1000',
    );
    await fill(user, within(second!).getByRole('textbox', { name: variantText.price }), '1200');
    await user.click(save());

    await waitFor(() => expect(router.state.location.pathname).toBe('/admin/urunler/p9'));
    expect(sent).toEqual({
      categoryId: 'c1',
      productType: 'HONEY',
      taxRate: 1,
      originRegion: 'Zonguldak',
      harvestYear: 2026,
      isFeatured: true,
      translations: {
        tr: { slug: 'kestane-bali', name: 'Kestane Balı', shortDescription: 'Koyu ve hafif acı' },
      },
      variants: [
        {
          sku: 'BAL-KST-250',
          weightGrams: 250,
          packaging: 'GLASS',
          price: '349.90',
          compareAtPrice: '399.90',
          lowStockThreshold: 5,
          stockQuantity: 40,
          sortOrder: 0,
        },
        {
          sku: 'BAL-KST-1000',
          weightGrams: 1000,
          price: '1200.00',
          lowStockThreshold: 5,
          stockQuantity: 0,
          sortOrder: 1,
        },
      ],
    });
    // The new product opens on its images, the next step before publishing.
    expect(await screen.findByText(trAdmin.adminCatalog.productEdit.created)).toBeInTheDocument();
    expect(tab(form.tabs.images)).toHaveAttribute('aria-selected', 'true');
  });

  it('puts the backend field errors on the fields, nested paths included', async () => {
    const user = userEvent.setup();
    server.use(
      http.post(`${ADMIN_API}/products`, () =>
        validationFailed([
          { field: 'translations[tr].name', code: 'Size' },
          { field: 'categoryId', code: 'CATEGORY_NOT_FOUND' },
          { field: 'taxRate', code: 'TAX_RATE_INVALID' },
          { field: 'variants[0].compareAtPrice', code: 'COMPARE_AT_PRICE_NOT_GREATER' },
        ]),
      ),
    );
    await openNewForm();
    await fill(user, field(form.name), 'Kestane Balı');
    await user.selectOptions(select(form.category), 'c1');
    await user.selectOptions(select(form.type), 'HONEY');
    await user.click(tab(form.tabs.variants));
    await user.click(screen.getByRole('button', { name: variantText.add }));
    const first = screen.getByRole('group', { name: 'Varyant 1' });
    await fill(user, within(first).getByRole('textbox', { name: variantText.sku }), 'BAL-250');
    await fill(user, within(first).getByRole('textbox', { name: variantText.weightGrams }), '250');
    await fill(user, within(first).getByRole('textbox', { name: variantText.price }), '100');
    await user.click(save());

    // The first field with an error is on the general tab.
    expect(await screen.findByText(tr.validation.Size)).toBeInTheDocument();
    expect(field(form.name)).toHaveAccessibleDescription(tr.validation.Size);
    expect(select(form.category)).toHaveAccessibleDescription(tr.validation.CATEGORY_NOT_FOUND);
    expect(select(form.taxRate)).toHaveAccessibleDescription(
      `${form.taxRateHint} ${tr.validation.TAX_RATE_INVALID}`,
    );
    await user.click(tab(form.tabs.variants));
    expect(
      within(screen.getByRole('group', { name: 'Varyant 1' })).getByText(
        tr.validation.COMPARE_AT_PRICE_NOT_GREATER,
      ),
    ).toBeInTheDocument();
  });

  it('shows a field error no field takes, such as LOCALE_UNSUPPORTED, above the form', async () => {
    const user = userEvent.setup();
    server.use(
      http.post(`${ADMIN_API}/products`, () =>
        validationFailed([{ field: 'translations', code: 'LOCALE_UNSUPPORTED' }]),
      ),
    );
    await openNewForm();
    await fill(user, field(form.name), 'Kestane Balı');
    await user.selectOptions(select(form.category), 'c1');
    await user.selectOptions(select(form.type), 'HONEY');
    await user.click(save());

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.validation.LOCALE_UNSUPPORTED);
  });

  it.each([
    ['SKU_TAKEN', tr.errors.SKU_TAKEN],
    ['VARIANT_DUPLICATE', tr.errors.VARIANT_DUPLICATE],
  ])('shows 409 %s above the form and opens the variants', async (code, message) => {
    const user = userEvent.setup();
    server.use(http.post(`${ADMIN_API}/products`, () => problem(409, code)));
    await openNewForm();
    await fill(user, field(form.name), 'Kestane Balı');
    await user.selectOptions(select(form.category), 'c1');
    await user.selectOptions(select(form.type), 'HONEY');
    await user.click(save());

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    expect(tab(form.tabs.variants)).toHaveAttribute('aria-selected', 'true');
  });
});

describe('ProductFormPage: saved product', () => {
  it('loads the product and never changes the slug with the name', async () => {
    const user = userEvent.setup();
    await openEditForm();

    expect(
      screen.getByRole('heading', { level: 1, name: trAdmin.adminCatalog.productEdit.title }),
    ).toBeInTheDocument();
    expect(field(form.slug)).toHaveValue('kestane-bali');
    expect(select(form.taxRate)).toHaveValue('1');
    await user.clear(field(form.name));
    await fill(user, field(form.name), 'Devrek Kestane Balı');
    expect(field(form.slug)).toHaveValue('kestane-bali');

    // The tax rate of a saved product is not replaced either.
    await user.selectOptions(select(form.type), 'BEESWAX');
    await user.selectOptions(select(form.type), 'POLLEN');
    expect(select(form.taxRate)).toHaveValue('1');
  });

  it('saves the fields with the version it read', async () => {
    const user = userEvent.setup();
    let sent: ProductUpdateRequest | undefined;
    server.use(
      http.put(`${ADMIN_API}/products/p1`, async ({ request }) => {
        sent = (await request.json()) as ProductUpdateRequest;
        return HttpResponse.json(
          product({
            version: 8,
            translations: { tr: { slug: 'kestane-bali', name: 'Devrek Kestane Balı' } },
          }),
        );
      }),
    );
    await openEditForm();

    await user.clear(field(form.name));
    await fill(user, field(form.name), 'Devrek Kestane Balı');
    await user.clear(field(form.description));
    await user.click(save(form.submitUpdate));

    expect(await screen.findByText(trAdmin.adminCatalog.productEdit.saved)).toBeInTheDocument();
    expect(sent).toEqual({
      categoryId: 'c1',
      productType: 'HONEY',
      taxRate: 1,
      originRegion: 'Zonguldak',
      harvestYear: 2026,
      isFeatured: false,
      translations: {
        tr: {
          slug: 'kestane-bali',
          name: 'Devrek Kestane Balı',
          shortDescription: 'Koyu ve hafif acı',
        },
      },
      version: 7,
    });
  });

  it('fills empty fields the backend sends as null with nothing and saves them', async () => {
    const user = userEvent.setup();
    let sent: ProductUpdateRequest | undefined;
    server.use(
      http.put(`${ADMIN_API}/products/p1`, async ({ request }) => {
        sent = (await request.json()) as ProductUpdateRequest;
        return HttpResponse.json(product({ version: 8 }));
      }),
    );
    await openEditForm(
      product({
        originRegion: null,
        harvestYear: null,
        translations: {
          tr: {
            slug: 'kestane-bali',
            name: 'Kestane Balı',
            shortDescription: null,
            description: null,
            storageInfo: null,
            usageWarnings: null,
          },
        },
      }),
    );

    expect(field(form.shortDescription)).toHaveValue('');
    await user.click(tab(form.tabs.details));
    expect(field(form.originRegion)).toHaveValue('');
    expect(field(form.harvestYear)).toHaveValue('');
    expect(screen.queryByDisplayValue('null')).not.toBeInTheDocument();
    await user.click(save(form.submitUpdate));

    expect(await screen.findByText(trAdmin.adminCatalog.productEdit.saved)).toBeInTheDocument();
    expect(sent).toEqual({
      categoryId: 'c1',
      productType: 'HONEY',
      taxRate: 1,
      isFeatured: false,
      translations: { tr: { slug: 'kestane-bali', name: 'Kestane Balı' } },
      version: 7,
    });
  });

  it('keeps the version it was filled from when a background read brings a newer one', async () => {
    const user = userEvent.setup();
    let sent: ProductUpdateRequest | undefined;
    const { queryClient } = await openEditForm();
    // Another admin saved meanwhile; a refetch (window focus, staleTime) brings their copy.
    server.use(
      http.get(`${ADMIN_API}/products/p1`, () =>
        HttpResponse.json(
          product({
            version: 8,
            translations: { tr: { slug: 'kestane-bali', name: 'Başkası Değiştirdi' } },
          }),
        ),
      ),
      http.put(`${ADMIN_API}/products/p1`, async ({ request }) => {
        sent = (await request.json()) as ProductUpdateRequest;
        return problem(409, 'CONCURRENT_MODIFICATION');
      }),
    );
    await queryClient.refetchQueries({ queryKey: getAdminGetProductQueryKey('p1') });

    await user.type(field(form.name), ' 2');
    await user.click(save(form.submitUpdate));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(tr.errors.CONCURRENT_MODIFICATION);
    expect(
      within(alert).getByRole('button', { name: trAdmin.adminCatalog.reload }),
    ).toBeInTheDocument();
    expect(sent?.version).toBe(7);
    expect(sent?.translations.tr?.name).toBe('Kestane Balı 2');
  });

  it('shows 409 PRODUCT_SLUG_TAKEN on the slug', async () => {
    const user = userEvent.setup();
    server.use(http.put(`${ADMIN_API}/products/p1`, () => problem(409, 'PRODUCT_SLUG_TAKEN')));
    await openEditForm();

    await user.click(tab(form.tabs.details));
    await user.click(save(form.submitUpdate));

    expect(await screen.findByText(tr.errors.PRODUCT_SLUG_TAKEN)).toBeInTheDocument();
    expect(tab(form.tabs.general)).toHaveAttribute('aria-selected', 'true');
    expect(field(form.slug)).toHaveAttribute('aria-invalid', 'true');
  });

  it('asks for a reload after 409 CONCURRENT_MODIFICATION and loads the current copy', async () => {
    const user = userEvent.setup();
    let reads = 0;
    server.use(
      http.get(`${ADMIN_API}/products/p1`, () => {
        reads += 1;
        return HttpResponse.json(
          reads === 1
            ? product()
            : product({
                version: 9,
                translations: { tr: { slug: 'kestane-bali', name: 'Başkası Değiştirdi' } },
              }),
        );
      }),
      http.put(`${ADMIN_API}/products/p1`, () => problem(409, 'CONCURRENT_MODIFICATION')),
    );
    categoriesApi();
    renderAdminCatalog('/admin/urunler/p1');
    await screen.findByDisplayValue('Kestane Balı');

    await user.type(field(form.name), ' 2');
    await user.click(save(form.submitUpdate));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(tr.errors.CONCURRENT_MODIFICATION);
    await user.click(within(alert).getByRole('button', { name: trAdmin.adminCatalog.reload }));

    expect(await screen.findByDisplayValue('Başkası Değiştirdi')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('publishes the product with its version and explains PRODUCT_NO_ACTIVE_VARIANT', async () => {
    const user = userEvent.setup();
    const sent: ProductActiveRequest[] = [];
    server.use(
      http.patch(`${ADMIN_API}/products/p1/active`, async ({ request }) => {
        sent.push((await request.json()) as ProductActiveRequest);
        return sent.length === 1
          ? problem(409, 'PRODUCT_NO_ACTIVE_VARIANT')
          : HttpResponse.json(product({ isActive: true, version: 8 }));
      }),
    );
    await openEditForm();
    const active = screen.getByRole('switch', { name: trAdmin.adminCatalog.productEdit.active });

    await user.click(active);
    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.PRODUCT_NO_ACTIVE_VARIANT);
    expect(active).not.toBeChecked();

    await user.click(active);
    expect(await screen.findByText(trAdmin.adminCatalog.productEdit.activated)).toBeInTheDocument();
    expect(active).toBeChecked();
    expect(sent).toEqual([
      { isActive: true, version: 7 },
      { isActive: true, version: 7 },
    ]);
  });

  it('says when the product does not exist', async () => {
    categoriesApi();
    server.use(http.get(`${ADMIN_API}/products/nope`, () => problem(404, 'RESOURCE_NOT_FOUND')));
    renderAdminCatalog('/admin/urunler/nope');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      trAdmin.adminCatalog.productEdit.notFound,
    );
    expect(screen.getByRole('link', { name: form.backToList })).toHaveAttribute(
      'href',
      '/admin/urunler',
    );
  });
});

describe('ProductFormPage: what admins changed', () => {
  it('has no link to it without audit:read', async () => {
    await openEditForm();

    expect(screen.queryByRole('link', { name: trAdmin.admin.history })).not.toBeInTheDocument();
  });

  it('links to it with audit:read', async () => {
    categoriesApi();
    productApi(product());
    renderAdminCatalog(`/admin/urunler/${product().id}`, ['audit:read']);

    expect(await screen.findByRole('link', { name: trAdmin.admin.history })).toHaveAttribute(
      'href',
      `/admin/islem-kayitlari?type=PRODUCT&entity=${product().id}`,
    );
  });
});
