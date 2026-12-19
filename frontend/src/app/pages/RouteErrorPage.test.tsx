import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { renderRoutes } from '@/test/render';
import { watchChunkFailures } from '../stale-chunk';
import { RouteErrorPage } from './RouteErrorPage';

const reload = vi.fn();

/** A page whose file cannot be loaded: Vite reports the error and then throws it. */
function renderMissingFile() {
  renderRoutes(
    [
      {
        path: '/',
        ErrorBoundary: RouteErrorPage,
        HydrateFallback: () => null,
        lazy: () => {
          const payload = new TypeError('Failed to fetch /assets/HomePage-1a2b3c.js');
          window.dispatchEvent(Object.assign(new Event('vite:preloadError'), { payload }));
          return Promise.reject(payload);
        },
      },
    ],
    '/',
  );
}

function renderBrokenPage() {
  renderRoutes(
    [
      {
        path: '/',
        ErrorBoundary: RouteErrorPage,
        Component: () => {
          throw new Error('secret detail');
        },
      },
    ],
    '/',
  );
}

const title = () => screen.findByRole('heading', { level: 1, name: tr.pages.error.title });

describe('RouteErrorPage', () => {
  beforeAll(watchChunkFailures);

  beforeEach(() => {
    sessionStorage.clear();
    vi.stubGlobal('location', { href: window.location.href, reload });
    // React and the router log what they catch.
    vi.spyOn(console, 'error').mockImplementation(() => {});
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    reload.mockReset();
  });

  it('offers a reload and the home page, without the details of the error', async () => {
    renderBrokenPage();

    expect(await title()).toBeInTheDocument();
    expect(screen.queryByText(/secret detail/)).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: tr.nav.home })).toHaveAttribute('href', '/');
    expect(reload).not.toHaveBeenCalled();

    await userEvent.setup().click(screen.getByRole('button', { name: tr.pages.error.reload }));
    expect(reload).toHaveBeenCalledOnce();
  });

  it('reloads by itself when the file of a page is gone, but only once', async () => {
    renderMissingFile();

    await waitFor(() => expect(reload).toHaveBeenCalled());
    expect(screen.getByRole('status')).toHaveTextContent(tr.common.loading);
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    const reloads = reload.mock.calls.length;

    // The same page after the reload.
    renderMissingFile();

    expect(await title()).toBeInTheDocument();
    expect(reload).toHaveBeenCalledTimes(reloads);
  });

  it('does not reload without a connection: the browser would replace the shop with its own error', async () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    renderMissingFile();

    expect(await title()).toBeInTheDocument();
    expect(reload).not.toHaveBeenCalled();
  });
});
