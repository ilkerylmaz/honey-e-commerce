import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { useAuthStore } from '@/shared/auth/auth-store';
import { useToastStore } from '@/shared/ui/toast-store';
import { API, guestHandlers, problem } from '@/test/auth';
import { favoritesApi } from '@/test/favorites';
import { renderRoutes } from '@/test/render';
import { server } from '@/test/server';
import { FavoriteButton } from './FavoriteButton';

const render = (path = '/') =>
  renderRoutes(
    [
      { path: '/giris', element: <p>login</p> },
      { path: '*', element: <FavoriteButton product={{ id: 'p1', name: 'Kestane Balı' }} /> },
    ],
    path,
  );
const heart = () => screen.getByRole('button', { name: 'Favori: Kestane Balı' });
const pressed = (value: boolean) =>
  waitFor(() => expect(heart()).toHaveAttribute('aria-pressed', String(value)));
const signIn = () => useAuthStore.getState().setToken('token');

describe('FavoriteButton', () => {
  // Spec F3 §10, criterion 17.
  it('adds the product and takes it away again', async () => {
    const api = favoritesApi([]);
    signIn();
    render();
    const user = userEvent.setup();

    await user.click(heart());
    await pressed(true);
    await waitFor(() => expect(api.ids).toEqual(['p1']));

    await user.click(heart());
    await pressed(false);
    await waitFor(() => expect(api.ids).toEqual([]));
    expect(api.calls).toEqual(['PUT p1', 'DELETE p1']);
  });

  it('shows a stored favorite', async () => {
    favoritesApi([], ['p1']);
    signIn();
    render();

    await pressed(true);
  });

  it('changes at once and goes back with a toast when the server refuses', async () => {
    favoritesApi([], ['p2']);
    server.use(
      http.put(`${API}/me/favorites/:id`, async () => {
        await delay(100);
        return problem(409, 'FAVORITE_LIMIT_REACHED');
      }),
    );
    signIn();
    const { queryClient } = render();
    await waitFor(() => expect(queryClient.isFetching()).toBe(0));

    await userEvent.setup().click(heart());

    await pressed(true);
    expect(useToastStore.getState().toasts).toEqual([]);
    await pressed(false);
    expect(useToastStore.getState().toasts).toMatchObject([
      { tone: 'error', title: tr.favorites.failed, lines: [tr.errors.FAVORITE_LIMIT_REACHED] },
    ]);
  });

  it('sends quick presses in order and ends with the last one', async () => {
    const api = favoritesApi([]);
    let first = true;
    server.use(
      http.put(`${API}/me/favorites/:id`, async () => {
        if (first) {
          first = false;
          await delay(80);
        }
        return undefined;
      }),
    );
    signIn();
    const { queryClient } = render();
    await waitFor(() => expect(queryClient.isFetching()).toBe(0));
    const user = userEvent.setup();

    await user.click(heart());
    await pressed(true);
    await user.click(heart());
    await pressed(false);

    await waitFor(() => expect(api.calls).toEqual(['PUT p1', 'DELETE p1']));
    await waitFor(() => expect(queryClient.isMutating() + queryClient.isFetching()).toBe(0));
    await pressed(false);
  });

  // Criterion 18, first half.
  it('sends a guest to sign in, with the way back and the product', async () => {
    const api = favoritesApi([]);
    useAuthStore.getState().clear();
    const { router } = render('/kategori/bal?yore=Kars');

    await userEvent.setup().click(heart());

    expect(await screen.findByText('login')).toBeInTheDocument();
    const params = new URLSearchParams(router.state.location.search);
    expect(params.get('next')).toBe('/kategori/bal?yore=Kars');
    expect(params.get('favorite')).toBe('p1');
    expect(api.calls).toEqual([]);
  });

  it('waits at start-up to learn whether somebody is signed in', async () => {
    server.use(...guestHandlers());
    const { router } = render();
    expect(useAuthStore.getState().status).toBe('unknown');

    await userEvent.setup().click(heart());

    await waitFor(() => expect(router.state.location.pathname).toBe('/giris'));
  });
});
