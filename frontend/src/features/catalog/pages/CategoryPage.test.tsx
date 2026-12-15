import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { http } from 'msw';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import {
  categoriesApi,
  filtersApi,
  page,
  products,
  productsApi,
  renderCatalog,
  summary,
  preloadCatalogPages,
} from '../test-utils';

const listing = tr.catalog.listing;

const filterOptions = {
  types: ['HONEY' as const],
  weights: [450, 1000],
  packagings: ['GLASS' as const, 'TIN' as const],
  origins: ['Erzurum', 'Artvin'],
  harvestYears: [2025],
};

/** Pages of 12 out of `total` products, answering the requested `page`. */
function pagedApi(total: number) {
  return productsApi((url) => {
    const number = Number(url.searchParams.get('page') ?? 0);
    const size = Number(url.searchParams.get('size'));
    const from = number * size + 1;
    const count = Math.max(0, Math.min(size, total - number * size));
    return page(products(count, from), {
      number,
      size,
      totalElements: total,
      totalPages: Math.ceil(total / size),
    });
  });
}

const sidebar = () => screen.getByRole('complementary');
const findSidebar = () => screen.findByRole('complementary');

describe('CategoryPage', () => {
  beforeAll(preloadCatalogPages, 30_000);

  it('shows the category with its products, count and price', async () => {
    categoriesApi();
    filtersApi(filterOptions);
    const requests = productsApi(() =>
      page([
        summary(),
        summary({
          id: 'p2',
          slug: 'kestane-bali',
          name: 'Kestane balı',
          priceFrom: '469.00',
          hasMultipleVariants: true,
        }),
      ]),
    );
    renderCatalog('/kategori/bal');

    expect(await screen.findByRole('heading', { level: 1, name: 'Ballar' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Yayla çiçek balı' })).toHaveAttribute(
      'href',
      '/urun/yayla-cicek-bali',
    );
    expect(screen.getByText('₺389,00')).toBeInTheDocument();
    // A product with several variants says the price is the lowest one.
    const chestnut = screen.getByRole('link', { name: 'Kestane balı' }).closest('article')!;
    expect(within(chestnut).getByText(tr.catalog.price.from)).toBeInTheDocument();
    expect(screen.getByText('2 ürün')).toBeInTheDocument();
    expect(requests[0]?.get('category')).toBe('bal');
    expect(requests[0]?.get('size')).toBe('12');
    expect(requests[0]?.get('page')).toBe('0');
    expect(document.title).toBe(`Ballar · ${tr.app.name}`);
  });

  it('writes a picked filter and the sort to the URL and asks the API with them', async () => {
    categoriesApi();
    filtersApi(filterOptions);
    const requests = productsApi(() => page([summary()]));
    const { router } = renderCatalog('/kategori/bal');
    const user = userEvent.setup();

    await user.click(await within(await findSidebar()).findByRole('checkbox', { name: '1 kg' }));
    await waitFor(() => expect(router.state.location.search).toBe('?weight=1000'));

    await user.click(within(sidebar()).getByRole('checkbox', { name: 'Cam' }));
    await user.selectOptions(
      screen.getByRole('combobox', { name: listing.sort }),
      listing.sortOptions.newest,
    );
    await waitFor(() =>
      expect(router.state.location.search).toBe('?weight=1000&packaging=GLASS&sort=newest'),
    );
    await waitFor(() => {
      const last = requests.at(-1)!;
      expect(last.getAll('weight')).toEqual(['1000']);
      expect(last.getAll('packaging')).toEqual(['GLASS']);
      expect(last.get('sort')).toBe('newest');
    });

    // Unticking removes it again; the default sort is not written.
    await user.click(within(sidebar()).getByRole('checkbox', { name: '1 kg' }));
    await user.selectOptions(
      screen.getByRole('combobox', { name: listing.sort }),
      listing.sortOptions.featured,
    );
    await waitFor(() => expect(router.state.location.search).toBe('?packaging=GLASS'));
  });

  it('keeps the filters of the URL on reload and drops values the API would refuse', async () => {
    categoriesApi();
    filtersApi(filterOptions);
    const requests = productsApi(() => page([summary()]));
    renderCatalog(
      '/kategori/bal?origin=Erzurum&origin=Artvin&packaging=TIN&packaging=CARDBOARD&weight=abc&sort=relevance',
    );

    expect(
      await within(await findSidebar()).findByRole('checkbox', { name: 'Erzurum' }),
    ).toBeChecked();
    expect(within(sidebar()).getByRole('checkbox', { name: 'Artvin' })).toBeChecked();
    expect(within(sidebar()).getByRole('checkbox', { name: 'Teneke' })).toBeChecked();
    expect(within(sidebar()).getByRole('checkbox', { name: 'Cam' })).not.toBeChecked();
    // relevance needs a search text: the category falls back to its default order.
    expect(screen.getByRole('combobox', { name: listing.sort })).toHaveValue('featured');

    await waitFor(() => expect(requests).toHaveLength(1));
    const sent = requests[0]!;
    expect(sent.getAll('origin')).toEqual(['Erzurum', 'Artvin']);
    expect(sent.getAll('packaging')).toEqual(['TIN']);
    expect(sent.has('weight')).toBe(false);
    expect(sent.has('sort')).toBe(false);
  });

  it('asks for the filter values of the category and of the picked types', async () => {
    categoriesApi();
    const filterRequests = filtersApi({ ...filterOptions, types: ['POLLEN', 'PROPOLIS'] });
    productsApi(() => page([summary()]));
    renderCatalog('/kategori/ari-urunleri?type=POLLEN');

    expect(
      await within(await findSidebar()).findByRole('checkbox', { name: 'Polen' }),
    ).toBeChecked();
    expect(within(sidebar()).getByRole('checkbox', { name: 'Propolis' })).not.toBeChecked();
    await waitFor(() => expect(filterRequests).toHaveLength(2));
    expect(filterRequests.map((params) => params.toString()).sort()).toEqual([
      'category=ari-urunleri',
      'category=ari-urunleri&type=POLLEN',
    ]);
  });

  it('appends the next page with "Daha fazla yükle" and hides the button on the last page', async () => {
    categoriesApi();
    filtersApi();
    const requests = pagedApi(14);
    renderCatalog('/kategori/bal');
    const user = userEvent.setup();

    expect(await screen.findByRole('link', { name: 'Ürün 12' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Ürün 13' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: listing.loadMore }));

    expect(await screen.findByRole('link', { name: 'Ürün 14' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ürün 1' })).toBeInTheDocument();
    expect(screen.getAllByRole('article')).toHaveLength(14);
    expect(screen.queryByRole('button', { name: listing.loadMore })).not.toBeInTheDocument();
    expect(requests.map((params) => params.get('page'))).toEqual(['0', '1']);
    expect(screen.getByText('14 ürün')).toBeInTheDocument();
  });

  it('shows placeholders while loading, then the empty state', async () => {
    categoriesApi();
    filtersApi();
    let release: () => void = () => {};
    const gate = new Promise<void>((resolve) => (release = resolve));
    productsApi(async () => {
      await gate;
      return page([]);
    });
    renderCatalog('/kategori/bal');

    expect(await screen.findByText(listing.loading)).toBeInTheDocument();
    act(() => release());

    expect(
      await screen.findByRole('heading', { name: tr.catalog.category.emptyTitle }),
    ).toBeInTheDocument();
    expect(screen.queryByText(listing.loading)).not.toBeInTheDocument();
  });

  it('offers to clear the filters when nothing matches them', async () => {
    categoriesApi();
    filtersApi(filterOptions);
    productsApi(() => page([]));
    const { router } = renderCatalog('/kategori/bal?weight=450');
    const user = userEvent.setup();

    expect(await screen.findByRole('heading', { name: listing.noMatchTitle })).toBeInTheDocument();
    const panel = screen.getByRole('heading', { name: listing.noMatchTitle }).parentElement!;
    await user.click(within(panel).getByRole('button', { name: listing.clearFilters }));

    await waitFor(() => expect(router.state.location.search).toBe(''));
  });

  it('says the list could not be loaded and retries', async () => {
    categoriesApi();
    filtersApi();
    let fail = true;
    productsApi(() => (fail ? problem(400, 'VALIDATION_FAILED') : page([summary()])));
    renderCatalog('/kategori/bal');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(listing.loadFailed);
    expect(alert).toHaveTextContent(tr.errors.VALIDATION_FAILED);

    fail = false;
    await userEvent.setup().click(within(alert).getByRole('button', { name: tr.common.retry }));
    expect(await screen.findByRole('link', { name: 'Yayla çiçek balı' })).toBeInTheDocument();
  });

  it('shows the not found page for an unknown category', async () => {
    categoriesApi();
    filtersApi();
    productsApi(() => problem(404, 'RESOURCE_NOT_FOUND'));
    renderCatalog('/kategori/yok-boyle');

    expect(
      await screen.findByRole('heading', { level: 1, name: tr.pages.notFound.title }),
    ).toBeInTheDocument();
  });

  it('badges sold-out and discounted products', async () => {
    categoriesApi();
    filtersApi();
    productsApi(() =>
      page([
        summary({ stockStatus: 'OUT_OF_STOCK' }),
        summary({
          id: 'p2',
          slug: 'kestane-bali',
          name: 'Kestane balı',
          priceFrom: '400.00',
          compareAtPriceFrom: '500.00',
        }),
      ]),
    );
    renderCatalog('/kategori/bal');

    const soldOut = (await screen.findByRole('link', { name: 'Yayla çiçek balı' })).closest(
      'article',
    )!;
    expect(
      within(soldOut).getByText(tr.product.stockStatus.OUT_OF_STOCK, { ignore: '[aria-hidden]' }),
    ).toBeInTheDocument();

    const discounted = screen.getByRole('link', { name: 'Kestane balı' }).closest('article')!;
    expect(within(discounted).getByText('%20 indirim')).toBeInTheDocument();
    expect(within(discounted).getByText('₺500,00').tagName).toBe('S');
    expect(within(discounted).queryByText(tr.product.stockStatus.OUT_OF_STOCK)).toBeNull();
  });

  it('trusts the products API over a category list that does not know the slug yet', async () => {
    // e.g. a category added after the header cached the list.
    categoriesApi([]);
    filtersApi();
    productsApi(() => page([summary()]));
    renderCatalog('/kategori/yeni-kategori');

    expect(await screen.findByRole('link', { name: 'Yayla çiçek balı' })).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { level: 1, name: tr.catalog.category.title }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { name: tr.pages.notFound.title }),
    ).not.toBeInTheDocument();
  });

  it('says the filters could not be loaded and retries them', async () => {
    categoriesApi();
    productsApi(() => page([summary()]));
    let fail = true;
    server.use(
      http.get(`${API}/products/filters`, () =>
        fail ? problem(400, 'VALIDATION_FAILED') : Response.json(filterOptions),
      ),
    );
    renderCatalog('/kategori/bal');

    const panel = await findSidebar();
    const alert = await within(panel).findByRole('alert');
    expect(alert).toHaveTextContent(listing.filtersFailed);
    expect(alert).toHaveTextContent(tr.errors.VALIDATION_FAILED);
    // The products are still listed.
    expect(screen.getByRole('link', { name: 'Yayla çiçek balı' })).toBeInTheDocument();

    fail = false;
    await userEvent.setup().click(within(alert).getByRole('button', { name: tr.common.retry }));
    expect(await within(panel).findByRole('checkbox', { name: 'Erzurum' })).toBeInTheDocument();
  });

  it('keeps a picked value listed even when it is the only one on offer', async () => {
    categoriesApi();
    filtersApi(filterOptions); // a single type: HONEY
    productsApi(() => page([summary()]));
    const { router } = renderCatalog('/kategori/bal?type=HONEY');
    const user = userEvent.setup();

    const honeyType = await within(await findSidebar()).findByRole('checkbox', { name: 'Bal' });
    expect(honeyType).toBeChecked();
    await user.click(honeyType);

    await waitFor(() => expect(router.state.location.search).toBe(''));
    // Without a pick, a single type is no choice and is not offered.
    await waitFor(() =>
      expect(within(sidebar()).queryByRole('checkbox', { name: 'Bal' })).not.toBeInTheDocument(),
    );
  });

  it('says when the next page could not be loaded and retries it', async () => {
    categoriesApi();
    filtersApi();
    let failNext = true;
    const requests = productsApi((url) => {
      const number = Number(url.searchParams.get('page'));
      if (number === 1 && failNext) {
        return problem(400, 'VALIDATION_FAILED');
      }
      return page(products(number === 0 ? 12 : 2, number * 12 + 1), {
        number,
        totalElements: 14,
        totalPages: 2,
      });
    });
    renderCatalog('/kategori/bal');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: listing.loadMore }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(listing.loadMoreFailed);
    // What was already loaded stays, and the plain button waits for the retry.
    expect(screen.getAllByRole('article')).toHaveLength(12);
    expect(screen.queryByRole('button', { name: listing.loadMore })).not.toBeInTheDocument();

    failNext = false;
    await user.click(within(alert).getByRole('button', { name: tr.common.retry }));

    expect(await screen.findByRole('link', { name: 'Ürün 14' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(requests.map((params) => params.get('page'))).toEqual(['0', '1', '1']);
  });
});
