import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { API, problem } from '@/test/auth';
import { favoriteProducts, favoritesApi } from '@/test/favorites';
import { server } from '@/test/server';
import { renderAccount } from '../test-utils';

const texts = tr.account.favorites;
const ids = (count: number) => favoriteProducts(count).map((product) => product.id);
const card = (name: string) => screen.findByRole('link', { name });
const heart = (name: string) => screen.getByRole('button', { name: `Favori: ${name}` });
const cards = () =>
  within(screen.getByRole('group', { name: texts.title })).getAllByRole('article');

describe('FavoritesPage', () => {
  it('lists the favorites, newest first, with filled hearts', async () => {
    favoritesApi(favoriteProducts(2), ['p2', 'p1']);
    renderAccount('/hesabim/favoriler');

    expect(await card('Ürün 2')).toHaveAttribute('href', '/urun/urun-2');
    expect(cards().map((item) => within(item).getByRole('link').textContent)).toEqual([
      'Ürün 2',
      'Ürün 1',
    ]);
    await waitFor(() => expect(heart('Ürün 1')).toHaveAttribute('aria-pressed', 'true'));
  });

  it('drops a product whose heart is emptied, down to the empty state', async () => {
    const api = favoritesApi(favoriteProducts(2), ids(2));
    const { queryClient } = renderAccount('/hesabim/favoriler');
    await card('Ürün 1');
    await waitFor(() => expect(queryClient.isFetching()).toBe(0));
    const user = userEvent.setup();

    await user.click(heart('Ürün 1'));
    await waitFor(() => expect(screen.queryByText('Ürün 1')).not.toBeInTheDocument());
    expect(screen.getByRole('group', { name: texts.title })).toHaveFocus();
    await waitFor(() => expect(api.ids).toEqual(['p2']));

    await user.click(heart('Ürün 2'));
    expect(await screen.findByText(texts.emptyTitle)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: texts.browse })).toHaveAttribute('href', '/');
  });

  it('puts the product back when removing it fails', async () => {
    favoritesApi(favoriteProducts(1), ids(1));
    server.use(http.delete(`${API}/me/favorites/:id`, () => problem(500, 'INTERNAL_ERROR')));
    const { queryClient } = renderAccount('/hesabim/favoriler');
    await card('Ürün 1');
    await waitFor(() => expect(queryClient.isFetching()).toBe(0));

    await userEvent.setup().click(heart('Ürün 1'));

    await waitFor(() => expect(queryClient.isMutating() + queryClient.isFetching()).toBe(0));
    expect(await card('Ürün 1')).toBeInTheDocument();
    expect(heart('Ürün 1')).toHaveAttribute('aria-pressed', 'true');
  });

  it('loads more without skipping a product after a removal', async () => {
    const api = favoritesApi(favoriteProducts(30), ids(30));
    const { queryClient } = renderAccount('/hesabim/favoriler');
    await card('Ürün 1');
    expect(cards()).toHaveLength(24);
    await waitFor(() => expect(queryClient.isFetching()).toBe(0));
    const user = userEvent.setup();

    await user.click(heart('Ürün 1'));
    await waitFor(() => expect(api.ids).toHaveLength(29));
    const more = screen.getByRole('button', { name: tr.catalog.listing.loadMore });
    await waitFor(() => expect(more).toBeEnabled());
    await user.click(more);

    await waitFor(() => expect(cards()).toHaveLength(29));
    expect(await card('Ürün 25')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: tr.catalog.listing.loadMore })).toBeNull();
  });

  it('shows the empty state', async () => {
    favoritesApi([]);
    renderAccount('/hesabim/favoriler');

    expect(await screen.findByText(texts.emptyTitle)).toBeInTheDocument();
  });

  it('offers a retry when the list cannot be loaded', async () => {
    favoritesApi(favoriteProducts(1), ids(1));
    let failures = 1;
    server.use(
      http.get(`${API}/me/favorites`, () =>
        failures-- > 0 ? problem(400, 'VALIDATION_ERROR') : undefined,
      ),
      http.get(`${API}/me/favorites/ids`, () => HttpResponse.json(ids(1))),
    );
    renderAccount('/hesabim/favoriler');

    expect(await screen.findByText(texts.loadFailed)).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: tr.common.retry }));
    expect(await card('Ürün 1')).toBeInTheDocument();
  });
});
