import { Heart } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useLocation, useNavigate } from 'react-router';
import { useAuthStore } from '@/shared/auth/auth-store';
import { loginPathFor } from '@/shared/auth/next-path';
import { bootstrapSession } from '@/shared/auth/session';
import { cn } from '@/shared/lib/utils';
import { useIsFavorite, useToggleFavorite } from './favorites';

type FavoriteButtonProps = {
  product: { id: string; name: string };
  className?: string;
};

/**
 * The heart on product cards and the product page. A guest is sent to sign in; the login page then
 * adds the product and comes back here (spec F3 §9 "Favori kalbi").
 */
export function FavoriteButton({ product, className }: FavoriteButtonProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { pathname, search } = useLocation();
  const favorite = useIsFavorite(product.id);
  const { mutate } = useToggleFavorite();

  const toggle = async () => {
    // Pressed right after the page has opened: first learn whether somebody is signed in.
    await bootstrapSession();
    if (useAuthStore.getState().status === 'authenticated') {
      mutate({ productId: product.id, favorite: !favorite });
    } else {
      await navigate(loginPathFor(`${pathname}${search}`, { favorite: product.id }));
    }
  };

  return (
    <button
      type="button"
      // The name stays the same in both states; aria-pressed tells them apart.
      aria-label={t('favorites.toggle', { name: product.name })}
      aria-pressed={favorite}
      onClick={() => void toggle()}
      className={cn(
        'inline-flex size-11 shrink-0 items-center justify-center rounded-full border border-line bg-surface text-link transition-colors hover:bg-cream',
        className,
      )}
    >
      <Heart aria-hidden="true" className={cn('size-5', favorite && 'fill-current')} />
    </button>
  );
}
