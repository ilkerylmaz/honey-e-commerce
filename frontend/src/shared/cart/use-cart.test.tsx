import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import { http } from 'msw';
import type { ReactNode } from 'react';
import { expect, it } from 'vitest';
import { getGetCartQueryKey } from '@/shared/api/generated/endpoints/cart/cart';
import { useAuthStore } from '@/shared/auth/auth-store';
import { API } from '@/test/auth';
import { cartApi, chestnut, V1 } from '@/test/cart';
import { server } from '@/test/server';
import { useCartUiStore } from './cart-ui-store';
import { useCart } from './use-cart';

it.each([
  ['a customer who is still there', false, 1],
  ['somebody who has signed out meanwhile', true, 0],
])('keeps corrections for %s', async (_, signsOut, notices) => {
  cartApi({ [V1]: { ...chestnut, stock: 1 } }, [{ variantId: V1, quantity: 5 }]);
  server.use(
    http.get(`${API}/cart`, () => {
      if (signsOut) {
        useAuthStore.getState().clear();
      }
      return undefined;
    }),
  );
  useAuthStore.getState().setToken('token');
  const queryClient = new QueryClient();
  renderHook(() => useCart(), {
    wrapper: ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    ),
  });

  await waitFor(() =>
    expect(queryClient.getQueryState(getGetCartQueryKey())?.status).toBe('success'),
  );

  expect(useCartUiStore.getState().notices).toHaveLength(notices);
});
