import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type {
  AdminProductSummaryResponse,
  ProductActiveRequest,
} from '@/shared/api/generated/model';
import { problem } from '@/test/auth';
import { server } from '@/test/server';
import {
  ADMIN_API,
  categoriesApi,
  category,
  page,
  renderAdminCatalog,
  summary,
} from '../test-utils';

// The route loads this page lazily; importing it here transforms it before the tests start, so
// the first test does not spend its time budget on that.
import './ProductListPage';

const text = trAdmin.adminCatalog.products;

/** GET /admin/products answers with `list()`; records the query of every call. */
function listApi(list: () => AdminProductSummaryResponse[]) {
  const queries: Record<string, string>[] = [];
  server.use(
    http.get(`${ADMIN_API}/products`, ({ request }) => {
      queries.push(Object.fromEntries(new URL(request.url).searchParams));
      return HttpResponse.json(page(list()));
    }),
  );
  return queries;
}

const row = (name: string) => screen.getByRole('row', { name: new RegExp(name) });

describe('ProductListPage', () => {
  it('lists the products with type, category, stock summary and status', async () => {
    categoriesApi();
    listApi(() => [
      summary({ categoryName: 'Karakovan balları' }),
      summary({
        id: 'p2',
        name: 'Polen',
        slug: 'polen',
        productType: 'POLLEN',
        isActive: false,
        totalStock: 0,
        variantCount: 1,
        outOfStockVariantCount: 1,
        coverImage: { url: '/media/products/p2/a.jpg' },
      }),
    ]);
    renderAdminCatalog('/admin/urunler');

    expect(await screen.findByRole('heading', { level: 1, name: text.title })).toBeInTheDocument();
    await screen.findByRole('link', { name: 'Kestane Balı' });
    expect(document.title).toContain(text.title);

    const honey = row('Kestane Balı');
    expect(within(honey).getByText(tr.product.type.HONEY)).toBeInTheDocument();
    expect(within(honey).getByText('Karakovan balları')).toBeInTheDocument();
    expect(within(honey).getByText('40 adet')).toBeInTheDocument();
    expect(within(honey).getByRole('switch', { name: 'Kestane Balı yayında' })).toBeChecked();
    expect(within(honey).getByRole('link', { name: `${text.edit}: Kestane Balı` })).toHaveAttribute(
      'href',
      '/admin/urunler/p1',
    );

    const pollen = row('Polen');
    expect(within(pollen).getByText('1 varyant tükendi')).toBeInTheDocument();
    expect(within(pollen).getByRole('switch')).not.toBeChecked();
    // Image paths from the backend's root are loaded from the API.
    expect(pollen.querySelector('img')).toHaveAttribute(
      'src',
      'http://localhost:8080/media/products/p2/a.jpg',
    );
  });

  it('reads the filters from the URL and keeps every change in it', async () => {
    const user = userEvent.setup();
    categoriesApi([
      category(),
      category({ id: 'c2', translations: { tr: { slug: 'polen', name: 'Polen' } } }),
    ]);
    const queries = listApi(() => [summary()]);
    const { router } = renderAdminCatalog(
      '/admin/urunler?q=kestane&category=c1&status=inactive&page=2',
    );

    await screen.findByRole('link', { name: 'Kestane Balı' });
    expect(queries[0]).toEqual({
      q: 'kestane',
      category: 'c1',
      status: 'inactive',
      page: '1',
      size: '20',
    });
    expect(screen.getByRole('searchbox', { name: text.searchLabel })).toHaveValue('kestane');
    expect(screen.getByRole('combobox', { name: text.status })).toHaveValue('inactive');
    await waitFor(() =>
      expect(screen.getByRole('combobox', { name: text.category })).toHaveValue('c1'),
    );

    // A filter change goes back to the first page.
    await user.selectOptions(screen.getByRole('combobox', { name: text.status }), 'out_of_stock');
    await waitFor(() =>
      expect(router.state.location.search).toBe('?q=kestane&category=c1&status=out_of_stock'),
    );
    await waitFor(() =>
      expect(queries.at(-1)).toEqual({
        q: 'kestane',
        category: 'c1',
        status: 'out_of_stock',
        page: '0',
        size: '20',
      }),
    );

    await user.selectOptions(screen.getByRole('combobox', { name: text.category }), 'c2');
    await waitFor(() =>
      expect(router.state.location.search).toBe('?q=kestane&category=c2&status=out_of_stock'),
    );

    const search = screen.getByRole('searchbox', { name: text.searchLabel });
    await user.clear(search);
    await user.type(search, ' BAL-250 {Enter}');
    await waitFor(() =>
      expect(router.state.location.search).toBe('?q=BAL-250&category=c2&status=out_of_stock'),
    );

    await user.selectOptions(screen.getByRole('combobox', { name: text.status }), 'all');
    await waitFor(() => expect(router.state.location.search).toBe('?q=BAL-250&category=c2'));
  });

  it('pages through the results in the URL', async () => {
    const user = userEvent.setup();
    categoriesApi();
    const queries: string[] = [];
    server.use(
      http.get(`${ADMIN_API}/products`, ({ request }) => {
        queries.push(new URL(request.url).searchParams.get('page') ?? '');
        return HttpResponse.json(page([summary()], 3));
      }),
    );
    const { router } = renderAdminCatalog('/admin/urunler');

    await screen.findByText('Sayfa 1 / 3');
    expect(screen.getByRole('button', { name: trAdmin.admin.pagination.previous })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: trAdmin.admin.pagination.next }));

    await screen.findByText('Sayfa 2 / 3');
    expect(router.state.location.search).toBe('?page=2');
    expect(queries).toEqual(['0', '1']);
  });

  it('publishes a product with the version of its row', async () => {
    const user = userEvent.setup();
    categoriesApi();
    let active = false;
    listApi(() => [summary({ isActive: active, version: active ? 5 : 4 })]);
    let sent: ProductActiveRequest | undefined;
    server.use(
      http.patch(`${ADMIN_API}/products/p1/active`, async ({ request }) => {
        sent = (await request.json()) as ProductActiveRequest;
        active = true;
        return HttpResponse.json({});
      }),
    );
    renderAdminCatalog('/admin/urunler');

    await user.click(await screen.findByRole('switch', { name: 'Kestane Balı yayında' }));

    expect(await screen.findByText('Kestane Balı yayına alındı.')).toBeInTheDocument();
    expect(sent).toEqual({ isActive: true, version: 4 });
    await waitFor(() =>
      expect(screen.getByRole('switch', { name: 'Kestane Balı yayında' })).toBeChecked(),
    );
  });

  it.each([
    ['PRODUCT_NO_ACTIVE_VARIANT', tr.errors.PRODUCT_NO_ACTIVE_VARIANT],
    ['CONCURRENT_MODIFICATION', tr.errors.CONCURRENT_MODIFICATION],
  ])('shows 409 %s and reloads the list', async (code, message) => {
    const user = userEvent.setup();
    categoriesApi();
    const queries = listApi(() => [summary({ isActive: false })]);
    server.use(http.patch(`${ADMIN_API}/products/p1/active`, () => problem(409, code)));
    renderAdminCatalog('/admin/urunler');

    await user.click(await screen.findByRole('switch', { name: 'Kestane Balı yayında' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    await waitFor(() => expect(queries).toHaveLength(2));
    expect(screen.getByRole('switch', { name: 'Kestane Balı yayında' })).not.toBeChecked();
  });

  it('tells an empty catalog from a filter without results', async () => {
    const user = userEvent.setup();
    categoriesApi();
    listApi(() => []);
    const { router } = renderAdminCatalog('/admin/urunler?status=inactive');

    expect(await screen.findByText(text.noResults)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: text.clearFilters }));

    expect(await screen.findByText(text.empty)).toBeInTheDocument();
    expect(router.state.location.search).toBe('');
    expect(screen.getByRole('link', { name: text.new })).toHaveAttribute(
      'href',
      '/admin/urunler/yeni',
    );
  });

  it('says so when the backend refuses a user without catalog:write', async () => {
    server.use(
      http.get(`${ADMIN_API}/categories`, () => problem(403, 'AUTH_ACCESS_DENIED')),
      http.get(`${ADMIN_API}/products`, () => problem(403, 'AUTH_ACCESS_DENIED')),
    );
    renderAdminCatalog('/admin/urunler');

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.AUTH_ACCESS_DENIED);
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });
});
