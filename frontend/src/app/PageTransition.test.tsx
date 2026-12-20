import { act, render, screen } from '@testing-library/react';
import { createMemoryRouter, Outlet } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { PageTransition } from './PageTransition';

function renderPages(slow: Promise<unknown> = Promise.resolve()) {
  const router = createMemoryRouter([
    {
      path: '/',
      element: (
        <>
          <Outlet />
          <PageTransition />
        </>
      ),
      children: [
        { index: true, element: <p>home</p> },
        { path: 'cart', element: <p>cart</p> },
        { path: 'slow', lazy: () => slow.then(() => ({ element: <p>slow</p> })) },
      ],
    },
  ]);
  render(<RouterProvider router={router} />);
  return router;
}

const overlay = () => screen.getByTestId('page-transition');
const pass = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms));

describe('PageTransition', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it('shows for a moment on the way to another page, without holding the page up', async () => {
    const router = renderPages();
    expect(overlay()).toHaveClass('hidden');

    await act(() => router.navigate('/cart'));
    expect(screen.getByText('cart')).toBeInTheDocument();
    expect(overlay()).not.toHaveClass('hidden');

    await pass(600);
    expect(overlay()).toHaveClass('hidden');
  });

  it('stays until a slow page is there', async () => {
    let arrive: () => void = () => {};
    const router = renderPages(new Promise<void>((resolve) => (arrive = resolve)));

    act(() => void router.navigate('/slow'));
    await pass(3000);
    expect(screen.getByText('home')).toBeInTheDocument();
    expect(overlay()).not.toHaveClass('hidden');

    arrive();
    await pass(0);
    expect(screen.getByText('slow')).toBeInTheDocument();
    expect(overlay()).toHaveClass('hidden');
  });

  it('does not show when only the filters of a page change', async () => {
    const router = renderPages();

    await act(() => router.navigate('/?sort=price'));
    expect(overlay()).toHaveClass('hidden');
  });
});
