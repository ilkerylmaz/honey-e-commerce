import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { ProductDetailResponse } from '@/shared/api/generated/model';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import { detail, preloadCatalogPages, renderCatalog, variant } from '../test-utils';

const texts = tr.catalog.product;

function productApi(product: ProductDetailResponse | Response) {
  server.use(
    http.get(`${API}/products/:slug`, () =>
      product instanceof Response ? product : HttpResponse.json(product),
    ),
  );
}

const threeVariants = detail({
  hasMultipleVariants: true,
  variants: [
    variant({ id: 'v1', weightGrams: 450, packaging: 'GLASS', price: '389.00' }),
    variant({
      id: 'v2',
      sku: 'BAL-YAYLA-1000',
      weightGrams: 1000,
      packaging: 'TIN',
      price: '720.00',
      compareAtPrice: '900.00',
      stockStatus: 'LOW_STOCK',
    }),
    variant({
      id: 'v3',
      sku: 'BAL-YAYLA-250',
      weightGrams: 250,
      packaging: 'GLASS',
      price: '229.00',
      stockStatus: 'OUT_OF_STOCK',
    }),
  ],
});

const addToCart = () => screen.getByRole('button', { name: tr.cart.add });

describe('ProductPage', () => {
  beforeAll(preloadCatalogPages, 30_000);

  it('shows the product with a breadcrumb back to its category', async () => {
    productApi(
      detail({
        originRegion: 'Erzurum',
        harvestYear: 2025,
        storageInfo: 'Serin ve kuru yerde sakla.',
      }),
    );
    renderCatalog('/urun/yayla-cicek-bali');

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Yayla çiçek balı' }),
    ).toBeInTheDocument();
    expect(document.title).toBe(`Yayla çiçek balı · ${tr.app.name}`);
    const breadcrumb = screen.getByRole('navigation', { name: tr.nav.breadcrumb });
    expect(within(breadcrumb).getByRole('link', { name: 'Ballar' })).toHaveAttribute(
      'href',
      '/kategori/bal',
    );
    expect(screen.getByRole('img', { name: 'Kavanoz önden' })).toHaveAttribute(
      'src',
      'https://cdn.example.com/products/p1/1.webp',
    );
    expect(screen.getByText('₺389,00')).toBeInTheDocument();
    expect(screen.getByText(tr.product.stockStatus.IN_STOCK)).toBeInTheDocument();

    const facts = screen.getByText(texts.origin).closest('dl')!;
    expect(within(facts).getByText('Erzurum')).toBeInTheDocument();
    expect(within(facts).getByText('2025')).toBeInTheDocument();
    expect(within(facts).getByText('450 g')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: texts.storage })).toBeInTheDocument();
    expect(screen.getByText('Serin ve kuru yerde sakla.')).toBeInTheDocument();
    // Markdown is rendered.
    expect(screen.getByText('açık altın').tagName).toBe('STRONG');
  });

  it('leaves out the product facts that are not filled in', async () => {
    productApi(detail({ originRegion: undefined, harvestYear: undefined, storageInfo: '  ' }));
    renderCatalog('/urun/yayla-cicek-bali');

    await screen.findByRole('heading', { level: 1, name: 'Yayla çiçek balı' });
    expect(screen.queryByText(texts.origin)).not.toBeInTheDocument();
    expect(screen.queryByText(texts.harvestYear)).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: texts.storage })).not.toBeInTheDocument();
    expect(screen.getByText(texts.netQuantity)).toBeInTheDocument();
  });

  it('shows the usage warnings in their own box only when they are filled in', async () => {
    productApi(detail({ usageWarnings: 'Bal, 1 yaş altındaki çocuklar için uygun değildir.' }));
    const { router } = renderCatalog('/urun/yayla-cicek-bali');

    const box = (await screen.findByRole('heading', { name: texts.warnings })).closest('section')!;
    expect(box).toHaveTextContent('Bal, 1 yaş altındaki çocuklar için uygun değildir.');

    productApi(detail({ id: 'p9', slug: 'kestane-bali', name: 'Kestane balı', usageWarnings: '' }));
    await router.navigate('/urun/kestane-bali');
    await screen.findByRole('heading', { level: 1, name: 'Kestane balı' });
    expect(screen.queryByRole('heading', { name: texts.warnings })).not.toBeInTheDocument();
  });

  it('follows the picked variant with price, discount, stock and the cart button', async () => {
    productApi(threeVariants);
    renderCatalog('/urun/yayla-cicek-bali');
    const user = userEvent.setup();

    const group = await screen.findByRole('group', { name: texts.variant });
    const small = within(group).getByRole('radio', { name: /250 g · Cam/ });
    const large = within(group).getByRole('radio', { name: /1 kg · Teneke/ });
    expect(within(group).getByRole('radio', { name: /450 g · Cam/ })).toBeChecked();
    expect(screen.getByText('₺389,00')).toBeInTheDocument();
    expect(screen.queryByText(/indirim/)).not.toBeInTheDocument();
    expect(addToCart()).toBeEnabled();

    await user.click(large);
    expect(large).toBeChecked();
    expect(screen.getByText('₺720,00')).toBeInTheDocument();
    expect(screen.getByText('₺900,00').tagName).toBe('S');
    expect(screen.getByText('%20 indirim')).toBeInTheDocument();
    expect(screen.getByText(tr.product.stockStatus.LOW_STOCK)).toBeInTheDocument();
    expect(
      screen.getByText(texts.perSize.replace('{{size}}', '1 kg · Teneke')),
    ).toBeInTheDocument();

    // A sold-out variant can be picked; it can never go to the cart.
    await user.click(small);
    expect(small).toBeChecked();
    expect(screen.getByText('₺229,00')).toBeInTheDocument();
    expect(
      screen.getAllByText(tr.product.stockStatus.OUT_OF_STOCK).some((node) => node.tagName === 'P'),
    ).toBe(true);
    expect(addToCart()).toBeDisabled();
    expect(addToCart()).toHaveAccessibleDescription(texts.soldOutNote);
  });

  it('can be used with the keyboard', async () => {
    productApi(threeVariants);
    renderCatalog('/urun/yayla-cicek-bali');
    const user = userEvent.setup();

    const first = await screen.findByRole('radio', { name: /450 g · Cam/ });
    first.focus();
    await user.keyboard('{ArrowRight}');

    expect(screen.getByRole('radio', { name: /1 kg · Teneke/ })).toBeChecked();
    expect(screen.getByText('₺720,00')).toBeInTheDocument();
  });

  it('starts on the first variant in stock', async () => {
    productApi(
      detail({
        variants: [
          variant({ id: 'v1', weightGrams: 250, price: '229.00', stockStatus: 'OUT_OF_STOCK' }),
          variant({ id: 'v2', weightGrams: 450, price: '389.00' }),
        ],
      }),
    );
    renderCatalog('/urun/yayla-cicek-bali');

    expect(await screen.findByRole('radio', { name: /450 g/ })).toBeChecked();
    expect(screen.getByText('₺389,00')).toBeInTheDocument();
  });

  it('never renders raw HTML from the description', async () => {
    productApi(
      detail({
        description: [
          'Güzel bal <img src=x onerror="window.__xss = 1">',
          '',
          '<script>window.__xss = 2</script>',
          '',
          '<b>kalın değil</b> ve [tıkla](javascript:alert(1)) ve [site](https://example.com)',
          '',
          'İzleme ![piksel](https://tracker.example/p.gif) yok',
        ].join('\n'),
      }),
    );
    renderCatalog('/urun/yayla-cicek-bali');

    const section = (await screen.findByRole('heading', { name: texts.description })).closest(
      'section',
    )!;
    // Neither raw HTML nor markdown images: the text cannot load anything on its own.
    expect(section.querySelector('img, script, b, [onerror]')).toBeNull();
    expect(section.innerHTML).not.toContain('tracker.example');
    expect(within(section).getByText(/İzleme/)).toBeInTheDocument();
    expect(within(section).getByText(/Güzel bal/)).toBeInTheDocument();
    expect((window as { __xss?: number }).__xss).toBeUndefined();

    const unsafe = within(section).getByText('tıkla').closest('a')!;
    expect(unsafe.getAttribute('href') ?? '').not.toMatch(/javascript/i);
    const external = within(section).getByRole('link', { name: /site/ });
    expect(external).toHaveAttribute('href', 'https://example.com');
    expect(external).toHaveAttribute('rel', 'noopener noreferrer');
    expect(external).toHaveAttribute('target', '_blank');
  });

  it('switches the gallery image with its thumbnails, cover first', async () => {
    productApi(
      detail({
        images: [
          { id: 'i2', url: '/media/products/p1/2.webp', altText: 'Petek', sortOrder: 1 },
          { id: 'i1', url: 'https://cdn.example.com/1.webp', altText: 'Kapak', sortOrder: 0 },
        ],
      }),
    );
    renderCatalog('/urun/yayla-cicek-bali');
    const user = userEvent.setup();

    const gallery = await screen.findByRole('region', { name: texts.gallery });
    // The picture the page is about comes before the other downloads (spec F6 §5.3).
    expect(within(gallery).getByRole('img', { name: 'Kapak' })).toHaveAttribute(
      'fetchpriority',
      'high',
    );
    const second = within(gallery).getByRole('button', {
      name: texts.showImage.replace('{{index}}', '2'),
    });

    await user.click(second);

    expect(second).toHaveAttribute('aria-pressed', 'true');
    // A path from the backend's root is loaded from the API's origin.
    expect(within(gallery).getByRole('img', { name: 'Petek' })).toHaveAttribute(
      'src',
      'http://localhost:8080/media/products/p1/2.webp',
    );
  });

  it('shows the not found page for an unknown or inactive product', async () => {
    productApi(problem(404, 'RESOURCE_NOT_FOUND'));
    renderCatalog('/urun/yok');

    expect(
      await screen.findByRole('heading', { level: 1, name: tr.pages.notFound.title }),
    ).toBeInTheDocument();
  });

  it('says the product could not be loaded and retries', async () => {
    let fail = true;
    server.use(
      http.get(`${API}/products/:slug`, () =>
        fail ? problem(429, 'RATE_LIMITED') : HttpResponse.json(detail()),
      ),
    );
    renderCatalog('/urun/yayla-cicek-bali');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent(texts.loadFailed);
    fail = false;
    await userEvent.setup().click(within(alert).getByRole('button', { name: tr.common.retry }));

    await waitFor(() =>
      expect(screen.getByRole('heading', { level: 1, name: 'Yayla çiçek balı' })).toBeVisible(),
    );
  });
});
