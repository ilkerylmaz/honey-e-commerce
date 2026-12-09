import { type QueryClient, useQueryClient } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import type { ReactNode } from 'react';
import { createMemoryRouter, type RouteObject } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { Providers } from '@/app/providers';

/** Renders with the app's real providers. Lives here so feature tests need not import src/app. */
export function renderWithProviders(ui: ReactNode) {
  return render(<Providers>{ui}</Providers>);
}

function CaptureClient({ into }: { into: { client?: QueryClient } }) {
  // eslint-disable-next-line react-hooks/immutability -- test-only probe that hands the client out
  into.client = useQueryClient();
  return null;
}

/**
 * Renders the given routes in a memory router at `path`. Returns the router, to inspect its
 * location, and the app's QueryClient, to inspect its caches.
 */
export function renderRoutes(routes: RouteObject[], path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const captured: { client?: QueryClient } = {};
  renderWithProviders(
    <>
      <CaptureClient into={captured} />
      <RouterProvider router={router} />
    </>,
  );
  if (!captured.client) {
    throw new Error('QueryClient was not captured');
  }
  return { router, queryClient: captured.client };
}
