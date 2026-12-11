import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import {
  filtersApi,
  page,
  preloadCatalogPages,
  products,
  productsApi,
  renderCatalog,
  summary,
} from '../test-utils';

const search = tr.catalog.search;
const listing = tr.catalog.listing;

describe('SearchPage', () => {
  beforeAll(preloadCatalogPages, 30_000);

  it('lists the results with their count, sorted by relevance', async () => {
    const filterRequests = filtersApi({
      types: ['HONEY', 'POLLEN'],
      weights: [],
      packagings: [],
      origins: [],
      harvestYears: [],
    });
    const requests = productsApi(() =>
      page([summary({ name: 'Kestane balı', slug: 'kestane-bali' })]),
    );
    renderCatalog('/arama?q=kestne');

    expect(await screen.findByRole('link', { name: 'Kestane balı' })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('“kestne” için 1 ürün bulundu.');
    expect(screen.getByRole('combobox', { name: listing.sort })).toHaveValue('relevance');
    expect(requests[0]?.get('q')).toBe('kestne');
    expect(requests[0]?.has('sort')).toBe(false);
    expect(requests[0]?.has('category')).toBe(false);
    expect(filterRequests[0]?.toString()).toBe('');
    expect(document.title).toBe(`kestne · ${search.title} · ${tr.app.name}`);
  });

  it('says nothing was found', async () => {
    filtersApi();
    productsApi(() => page([]));
    renderCatalog('/arama?q=xqzv');

    expect(
      await screen.findByRole('heading', { name: '“xqzv” için sonuç bulunamadı' }),
    ).toBeInTheDocument();
    expect(screen.getByText(search.emptyText)).toBeInTheDocument();
  });

  it('does not ask the API for a text shorter than 2 characters', async () => {
    const requests = productsApi(() => page([]));
    const filterRequests = filtersApi();
    renderCatalog('/arama?q=%20a%20');

    expect(await screen.findByText(search.tooShort)).toBeInTheDocument();
    await act(() => new Promise((resolve) => setTimeout(resolve, 50)));
    expect(requests).toHaveLength(0);
    expect(filterRequests).toHaveLength(0);
  });

  it('filters and loads more together with the search text', async () => {
    filtersApi({
      types: ['HONEY', 'POLLEN'],
      weights: [],
      packagings: [],
      origins: [],
      harvestYears: [],
    });
    const requests = productsApi((url) => {
      const number = Number(url.searchParams.get('page'));
      return page(products(number === 0 ? 12 : 3, number * 12 + 1), {
        number,
        totalElements: 15,
        totalPages: 2,
      });
    });
    const { router } = renderCatalog('/arama?q=bal');
    const user = userEvent.setup();

    const sidebar = await screen.findByRole('complementary');
    await user.click(await within(sidebar).findByRole('checkbox', { name: 'Polen' }));
    await waitFor(() => expect(router.state.location.search).toBe('?q=bal&type=POLLEN'));

    await user.click(await screen.findByRole('button', { name: listing.loadMore }));
    expect(await screen.findByRole('link', { name: 'Ürün 15' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: listing.loadMore })).not.toBeInTheDocument();

    const last = requests.at(-1)!;
    expect(last.get('q')).toBe('bal');
    expect(last.getAll('type')).toEqual(['POLLEN']);
    expect(last.get('page')).toBe('1');
  });
});
