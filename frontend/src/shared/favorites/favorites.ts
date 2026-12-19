import { type QueryClient, useMutation, useQueryClient } from '@tanstack/react-query';
import i18n from '@/i18n';
import { errorMessageKey } from '@/shared/api/error-message-key';
import {
  addFavorite,
  getListFavoriteIdsQueryKey,
  getListFavoritesQueryKey,
  removeFavorite,
  useListFavoriteIds,
} from '@/shared/api/generated/endpoints/favorites/favorites';
import { useAuthStore } from '@/shared/auth/auth-store';
import { isUuid } from '@/shared/lib/uuid';
import { showToast } from '@/shared/ui/toast-store';

/*
 * Favorites belong to an account (spec F3 §3). The cached ids decide what every heart shows, so a
 * toggle changes them first and the server afterwards.
 */

type Toggle = { productId: string; favorite: boolean };

const MUTATION_KEY = ['favorites'];

/** Whether the customer has marked the product; false for guests and until the ids are there. */
export function useIsFavorite(productId: string): boolean {
  const signedIn = useAuthStore((state) => state.status === 'authenticated');
  const { data } = useListFavoriteIds({
    query: { enabled: signedIn, select: (ids) => ids.includes(productId) },
  });
  return data ?? false;
}

function cacheFavorite(queryClient: QueryClient, { productId, favorite }: Toggle): void {
  queryClient.setQueryData<string[]>(getListFavoriteIdsQueryKey(), (ids) => {
    const others = ids?.filter((id) => id !== productId);
    return others && favorite ? [productId, ...others] : others;
  });
}

function refetchFavorites(queryClient: QueryClient): void {
  void queryClient.invalidateQueries({ queryKey: getListFavoriteIdsQueryKey() });
  void queryClient.invalidateQueries({ queryKey: getListFavoritesQueryKey() });
}

const showFailure = (error: unknown) =>
  showToast({
    tone: 'error',
    title: i18n.t('favorites.failed'),
    lines: [i18n.t(errorMessageKey(error))],
  });

/** Adds or removes a favorite: shown at once, taken back with a toast if the server refuses. */
export function useToggleFavorite() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationKey: MUTATION_KEY,
    // One after the other, so two quick presses reach the server in the order they were made.
    scope: { id: 'favorites' },
    mutationFn: ({ productId, favorite }: Toggle) =>
      favorite ? addFavorite(productId) : removeFavorite(productId),
    onMutate: async (toggle) => {
      // A read that started before would overwrite the change.
      await queryClient.cancelQueries({ queryKey: getListFavoriteIdsQueryKey() });
      cacheFavorite(queryClient, toggle);
    },
    onError: (error, { productId, favorite }) => {
      cacheFavorite(queryClient, { productId, favorite: !favorite });
      showFailure(error);
    },
    onSettled: () => {
      // Only after the last of several: an earlier answer would undo the presses still waiting.
      if (queryClient.isMutating({ mutationKey: MUTATION_KEY }) === 1) {
        refetchFavorites(queryClient);
      }
    },
  });
}

/** The `favorite` parameter of the login page if it can be a product id, otherwise null. */
export function safeFavoriteId(raw: string | null): string | null {
  return isUuid(raw) ? raw : null;
}

/**
 * Adds the product whose heart a guest pressed before signing in. Never rejects: signing in has
 * worked, so a failure is only told in a toast.
 */
export async function addFavoriteAfterSignIn(
  queryClient: QueryClient,
  productId: string,
): Promise<void> {
  try {
    await addFavorite(productId);
    refetchFavorites(queryClient);
  } catch (error) {
    showFailure(error);
  }
}
