import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { renderRoutes } from '@/test/render';
import { SearchBox } from './SearchBox';

const box = tr.catalog.searchBox;

function renderBox(path: string) {
  return renderRoutes([{ path: '*', element: <SearchBox /> }], path);
}

describe('SearchBox', () => {
  it('sends the trimmed text to the search page', async () => {
    const { router } = renderBox('/');
    const user = userEvent.setup();

    await user.type(screen.getByRole('searchbox', { name: box.label }), '  çiçek balı {Enter}');

    expect(router.state.location.pathname).toBe('/arama');
    expect(new URLSearchParams(router.state.location.search).get('q')).toBe('çiçek balı');
  });

  it('also searches with its button and ignores an empty text', async () => {
    const { router } = renderBox('/kategori/bal');
    const user = userEvent.setup();

    await user.click(screen.getByRole('button', { name: box.submit }));
    expect(router.state.location.pathname).toBe('/kategori/bal');

    await user.type(screen.getByRole('searchbox', { name: box.label }), 'polen');
    await user.click(screen.getByRole('button', { name: box.submit }));
    expect(`${router.state.location.pathname}${router.state.location.search}`).toBe(
      '/arama?q=polen',
    );
  });

  it('shows the searched text on the search page', async () => {
    const { router } = renderBox('/arama?q=kestane');

    expect(screen.getByRole('searchbox', { name: box.label })).toHaveValue('kestane');
    await router.navigate('/arama?q=propolis');
    expect(await screen.findByDisplayValue('propolis')).toBeInTheDocument();
    await router.navigate('/');
    expect(await screen.findByDisplayValue('')).toBeInTheDocument();
  });
});
