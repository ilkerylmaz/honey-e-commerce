import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { StrictMode } from 'react';
import { createMemoryRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { signOut } from '@/shared/auth/session';
import { useCartUiStore } from '@/shared/cart/cart-ui-store';
import { useGuestCartStore } from '@/shared/cart/guest-cart-store';
import { useToastStore } from '@/shared/ui/toast-store';
import { API, guestHandlers, problem, profile, signedInHandlers } from '@/test/auth';
import { cartApi, chestnut, pine, V1, V2, V3 } from '@/test/cart';
import { fakeJwt } from '@/test/jwt';
import { server } from '@/test/server';
import { Providers } from './providers';
import { routes } from './router';

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  );
  return router;
}

/** Products by slug, each with one variant. */
const productHandler = () =>
  http.get(`${API}/products/:slug`, ({ params }) => {
    const [id, name, price] =
      params.slug === 'kestane-bali' ? [V1, 'Kestane Balı', '300.00'] : [V2, 'Çam Balı', '200.00'];
    return HttpResponse.json({
      id: `p-${id}`,
      slug: params.slug,
      name,
      productType: 'HONEY',
      category: { slug: 'bal', name: 'Bal' },
      priceFrom: price,
      hasMultipleVariants: false,
      singleVariantId: id,
      stockStatus: 'IN_STOCK',
      isFeatured: false,
      images: [],
      variants: [{ id, sku: 'SKU', weightGrams: 450, price, stockStatus: 'IN_STOCK' }],
    });
  });

const loginHandlers = () => [
  http.post(`${API}/auth/login`, () => HttpResponse.json({ accessToken: fakeJwt('user-a') })),
  http.get(`${API}/me`, () => HttpResponse.json(profile())),
];

const cartButton = (count: number) =>
  screen.findByRole('button', { name: tr.nav.cart.replace('{{count}}', String(count)) });
const drawer = () => screen.findByRole('dialog', { name: tr.cart.drawer.title });

async function signInWithForm(user: ReturnType<typeof userEvent.setup>) {
  await user.type(await screen.findByLabelText(tr.auth.fields.email), 'deniz@example.com');
  await user.type(screen.getByLabelText(tr.auth.fields.password), 'kovan-bal-2026');
  await user.click(screen.getByRole('button', { name: tr.auth.login.submit }));
}

describe('cart', () => {
  beforeAll(async () => {
    await Promise.all([
      import('./layouts/StoreLayout'),
      import('./layouts/AuthLayout'),
      import('@/features/catalog/pages/HomePage'),
      import('@/features/catalog/pages/ProductPage'),
      import('@/features/cart/pages/CartPage'),
      import('@/features/auth/pages/LoginPage'),
    ]);
  }, 30_000);

  afterEach(() => {
    vi.useRealTimers();
  });

  // Criteria 1 and 9, and the phase's finish line (PLAN §15).
  it('merges what a guest added with the account’s cart after signing in', async () => {
    const api = cartApi(
      { [V1]: chestnut, [V2]: pine, [V3]: { name: 'Polen', price: 100, stock: 5 } },
      [
        { variantId: V3, quantity: 1 },
        { variantId: V1, quantity: 9 },
      ],
    );
    server.use(...guestHandlers(), ...loginHandlers(), productHandler());
    const user = userEvent.setup();
    const router = renderAt('/urun/kestane-bali');

    await user.click(await screen.findByRole('button', { name: tr.cart.quantity.increase }));
    await user.click(screen.getByRole('button', { name: tr.cart.add }));
    expect(await within(await drawer()).findByText('Kestane Balı')).toBeInTheDocument();
    await user.keyboard('{Escape}');
    expect(await cartButton(2)).toBeInTheDocument();

    await act(() => router.navigate('/urun/cam-bali'));
    await screen.findByRole('heading', { level: 1, name: 'Çam Balı' });
    await user.click(screen.getByRole('button', { name: tr.cart.add }));
    await user.click(
      await within(await drawer()).findByRole('link', { name: tr.cart.drawer.goToCart }),
    );
    await user.click(await screen.findByRole('link', { name: tr.cart.signInToContinue }));
    await signInWithForm(user);

    await waitFor(() => expect(router.state.location.pathname).toBe('/sepet'));
    expect(await screen.findByText('Sepetindeki ürünler (3)')).toBeInTheDocument();
    expect(api.stored).toEqual([
      { variantId: V3, quantity: 1 },
      { variantId: V1, quantity: 10 },
      { variantId: V2, quantity: 1 },
    ]);
    expect(await cartButton(12)).toBeInTheDocument();
    const toast = screen.getByText(tr.cart.notices.title).closest('li')!;
    expect(toast).toHaveTextContent('Kestane Balı: en fazla 10 adet');
    expect(useGuestCartStore.getState()).toMatchObject({ mergeId: null, items: [] });
    // The merge answered with the cart: nothing was read before it, or had to be after it.
    expect(api.calls.filter((call) => /merge|GET/.test(call))).toEqual(['POST /cart/merge']);
  });

  it('keeps the guest cart when merging fails and tries again on the next load', async () => {
    useGuestCartStore.getState().replaceItems([{ variantId: V1, quantity: 2 }]);
    const { mergeId } = useGuestCartStore.getState();
    const api = cartApi({ [V1]: chestnut, [V2]: pine }, [{ variantId: V2, quantity: 1 }]);
    let failures = 1;
    server.use(
      ...signedInHandlers(),
      http.post(`${API}/cart/merge`, () =>
        failures-- > 0 ? problem(500, 'INTERNAL_ERROR') : undefined,
      ),
    );
    const first = render(
      <Providers>
        <RouterProvider router={createMemoryRouter(routes, { initialEntries: ['/sepet'] })} />
      </Providers>,
    );

    expect(await screen.findByText(tr.cart.mergeFailed)).toBeInTheDocument();
    // The account's own cart is shown meanwhile.
    expect(await screen.findByRole('link', { name: 'Çam Balı' })).toBeInTheDocument();
    expect(useGuestCartStore.getState().mergeId).toBe(mergeId);

    first.unmount();
    renderAt('/sepet');
    expect(await screen.findByText('Sepetindeki ürünler (2)')).toBeInTheDocument();
    expect(api.bodies.find((body) => JSON.stringify(body)?.includes('mergeId'))).toMatchObject({
      mergeId,
    });
    expect(useGuestCartStore.getState().items).toEqual([]);
  });

  // React runs the effects twice in StrictMode, and another tab may send its token meanwhile.
  it('merges once, also when another tab brings the session', async () => {
    useGuestCartStore.getState().replaceItems([{ variantId: V1, quantity: 2 }]);
    const api = cartApi({ [V1]: chestnut });
    server.use(
      ...guestHandlers(),
      http.get(`${API}/me`, () => HttpResponse.json(profile())),
      http.post(`${API}/cart/merge`, async () => {
        await delay(50);
        return undefined;
      }),
    );
    render(
      <StrictMode>
        <Providers>
          <RouterProvider router={createMemoryRouter(routes, { initialEntries: ['/sepet'] })} />
        </Providers>
      </StrictMode>,
    );
    expect(await cartButton(2)).toBeInTheDocument();
    await screen.findByRole('link', { name: tr.cart.signInToContinue });

    const otherTab = new BroadcastChannel('kovan-auth');
    otherTab.postMessage({ type: 'token', accessToken: fakeJwt('user-a') });
    otherTab.postMessage({ type: 'token', accessToken: fakeJwt('user-a', { n: 2 }) });

    expect(await screen.findByRole('button', { name: tr.cart.checkout })).toBeInTheDocument();
    expect(api.calls.filter((call) => call === 'POST /cart/merge')).toHaveLength(1);
    expect(api.stored).toEqual([{ variantId: V1, quantity: 2 }]);
    otherTab.close();
  });

  it('tells nobody about a merge that ends after signing out', async () => {
    useGuestCartStore.getState().replaceItems([{ variantId: V1, quantity: 9 }]);
    const api = cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 9 }]);
    let answer = () => {};
    const held = new Promise<void>((resolve) => {
      answer = resolve;
    });
    server.use(
      ...signedInHandlers(),
      http.post(`${API}/auth/logout`, () => new HttpResponse(null, { status: 204 })),
      http.post(`${API}/cart/merge`, async () => {
        api.calls.push('merge held');
        await held;
        return undefined;
      }),
    );
    renderAt('/sepet');
    await waitFor(() => expect(api.calls).toContain('merge held'));

    await act(() => signOut());
    answer();
    await waitFor(() => expect(api.stored).toEqual([{ variantId: V1, quantity: 10 }]));
    // Time for the answer to arrive and be handled.
    await act(() => delay(50));

    expect(useToastStore.getState().toasts).toEqual([]);
    expect(useCartUiStore.getState().notices).toEqual([]);
    expect(await cartButton(0)).toBeInTheDocument();
  });

  // Criteria 3 and 6. Answers count as fresh for 30 seconds (app/query-client.ts).
  it('shows the current price and stock when the cart is opened again', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    const api = cartApi({ [V1]: chestnut, [V2]: { ...pine, stock: 0 } }, [
      { variantId: V1, quantity: 1 },
      { variantId: V2, quantity: 1 },
    ]);
    server.use(...signedInHandlers());
    const router = renderAt('/sepet');
    const summary = () => screen.getByRole('region', { name: tr.cart.summary.title });
    expect(await cartButton(1)).toBeInTheDocument();
    expect(within(summary()).getByText('₺300,00')).toBeInTheDocument();
    expect(screen.getByText(tr.product.stockStatus.OUT_OF_STOCK)).toBeInTheDocument();

    await act(() => router.navigate('/durum'));
    api.variants = { [V1]: { ...chestnut, price: 350 }, [V2]: { ...pine, stock: 4 } };
    vi.setSystemTime(Date.now() + 31_000);
    await act(() => router.navigate('/sepet'));

    expect(await cartButton(2)).toBeInTheDocument();
    expect(within(summary()).getByText('₺550,00')).toBeInTheDocument();
    expect(screen.queryByText(tr.product.stockStatus.OUT_OF_STOCK)).not.toBeInTheDocument();
    expect(screen.queryByText(tr.cart.notices.title)).not.toBeInTheDocument();
  });

  it('leaves nothing in the browser after signing out', async () => {
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 2 }]);
    server.use(
      ...signedInHandlers(),
      http.post(`${API}/auth/logout`, () => new HttpResponse(null, { status: 204 })),
    );
    renderAt('/sepet');
    expect(await cartButton(2)).toBeInTheDocument();

    await act(() => signOut());

    expect(await cartButton(0)).toBeInTheDocument();
    expect(await screen.findByText(tr.cart.empty.title)).toBeInTheDocument();
    expect(screen.queryByText('Kestane Balı')).not.toBeInTheDocument();
  });

  it('asks for nothing while a guest has no cart', async () => {
    const api = cartApi({});
    server.use(...guestHandlers());
    renderAt('/');

    await screen.findByRole('heading', { level: 1, name: tr.pages.home.title });
    await userEvent.setup().click(await cartButton(0));
    expect(await within(await drawer()).findByText(tr.cart.empty.title)).toBeInTheDocument();
    expect(api.calls).toEqual([]);
  });

  // Criterion 22: the drawer is a dialog that gives the focus back.
  it('closes the drawer with Escape and on navigation', async () => {
    cartApi({ [V1]: chestnut }, [{ variantId: V1, quantity: 1 }]);
    server.use(...signedInHandlers());
    const user = userEvent.setup();
    const router = renderAt('/');
    const button = await cartButton(1);

    await user.click(button);
    const dialog = await drawer();
    expect(dialog).toContainElement(document.activeElement as HTMLElement);
    await user.keyboard('{Escape}');
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(button).toHaveFocus();

    await user.click(button);
    await user.click(
      await within(await drawer()).findByRole('link', { name: tr.cart.drawer.goToCart }),
    );
    await waitFor(() => expect(router.state.location.pathname).toBe('/sepet'));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('holds a correction until the customer has seen it, and shows it once', async () => {
    // The backend reports it to the header's request on a page that does not show the cart.
    cartApi({ [V1]: { ...chestnut, stock: 3 } }, [{ variantId: V1, quantity: 5 }]);
    server.use(...signedInHandlers());
    const user = userEvent.setup();
    const router = renderAt('/');
    expect(await cartButton(3)).toBeInTheDocument();
    expect(useCartUiStore.getState().notices).toHaveLength(1);

    await act(() => router.navigate('/durum'));
    await user.click(await cartButton(3));
    const dialog = await drawer();
    expect(within(dialog).getByText(/Kestane Balı: en fazla 3 adet/)).toBeInTheDocument();
    await user.keyboard('{Escape}');
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    await act(() => router.navigate('/sepet'));
    expect(await screen.findByText('Sepetindeki ürünler (1)')).toBeInTheDocument();
    expect(screen.queryByText(/en fazla 3 adet/)).not.toBeInTheDocument();
  });
});
