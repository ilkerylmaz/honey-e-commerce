import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import {
  beeProducts,
  categoriesApi,
  honey,
  page,
  productsApi,
  renderCatalog,
  summary,
  preloadCatalogPages,
} from '../test-utils';

const home = tr.catalog.home;

const honeyProduct = summary();
const pollen = summary({
  id: 'p2',
  slug: 'ari-poleni',
  name: 'Arı poleni',
  productType: 'POLLEN',
  category: { slug: beeProducts.slug, name: beeProducts.name },
});

/** Featured products, narrowed to the requested category. */
function featuredApi() {
  return productsApi((url) => {
    const category = url.searchParams.get('category');
    const all = [honeyProduct, pollen];
    return page(category ? all.filter((item) => item.category.slug === category) : all);
  });
}

describe('HomePage', () => {
  beforeAll(preloadCatalogPages, 30_000);

  it('shows the hero, the category cards and the story', async () => {
    categoriesApi();
    featuredApi();
    renderCatalog('/');

    // The hero's headline is the page's title.
    expect(
      await screen.findByRole('heading', { level: 1, name: tr.pages.home.title }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: home.hero.cta })).toHaveAttribute(
      'href',
      '#kovan-seckisi',
    );

    const categories = screen
      .getByRole('heading', { level: 2, name: home.categories.title })
      .closest('section')!;
    const honeyCard = await within(categories).findByRole('link', { name: /Ballar/ });
    expect(honeyCard).toHaveAttribute('href', '/kategori/bal');
    expect(honeyCard).toHaveTextContent(honey.description!);
    expect(within(categories).getByRole('link', { name: /Arı ürünleri/ })).toHaveAttribute(
      'href',
      '/kategori/ari-urunleri',
    );

    expect(screen.getByRole('heading', { level: 2, name: home.story.title })).toBeInTheDocument();
  });

  it('shows the featured products and narrows them to a category with its tab', async () => {
    categoriesApi();
    const requests = featuredApi();
    renderCatalog('/');
    const user = userEvent.setup();

    const tabs = await screen.findByRole('tablist', { name: home.featured.tabs });
    expect(within(tabs).getByRole('tab', { name: home.featured.all })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    expect(await screen.findByRole('link', { name: 'Yayla çiçek balı' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Arı poleni' })).toBeInTheDocument();
    expect(requests[0]?.get('featured')).toBe('true');
    expect(requests[0]?.get('size')).toBe('8');
    expect(requests[0]?.has('category')).toBe(false);

    await user.click(await within(tabs).findByRole('tab', { name: beeProducts.name }));

    await waitFor(() =>
      expect(screen.queryByRole('link', { name: 'Yayla çiçek balı' })).not.toBeInTheDocument(),
    );
    expect(await screen.findByRole('link', { name: 'Arı poleni' })).toBeInTheDocument();
    const last = requests.at(-1)!;
    expect(last.get('category')).toBe('ari-urunleri');
    expect(last.get('featured')).toBe('true');
  });

  it('points to the category when it has no featured products', async () => {
    categoriesApi();
    productsApi((url) => page(url.searchParams.get('category') ? [] : [honeyProduct]));
    renderCatalog('/');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('tab', { name: beeProducts.name }));

    expect(await screen.findByText(home.featured.empty)).toBeInTheDocument();
    expect(
      screen.getByRole('link', { name: `${beeProducts.name} kategorisine git` }),
    ).toHaveAttribute('href', '/kategori/ari-urunleri');
  });

  it('says the categories could not be loaded', async () => {
    productsApi(() => page([honeyProduct]));
    // A 4xx answer is not retried, so the failure shows at once.
    server.use(http.get(`${API}/categories`, () => problem(400, 'VALIDATION_FAILED')));
    renderCatalog('/');

    expect(await screen.findByText(home.categories.loadFailed)).toBeInTheDocument();
    // The featured products do not depend on them.
    expect(await screen.findByRole('link', { name: 'Yayla çiçek balı' })).toBeInTheDocument();
  });
});
