import { Search } from 'lucide-react';
import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation, useNavigate, useSearchParams } from 'react-router';
import { cn } from '@/shared/lib/utils';
import { Button } from '@/shared/ui/button';
import { Input } from '@/shared/ui/input';

/** The API accepts 2–100 characters (spec F2 §5.1 "Arama"). */
export const MAX_QUERY_LENGTH = 100;

/** The search page's address for a text. */
export function searchPath(query: string): string {
  return `/arama?${new URLSearchParams({ q: query }).toString()}`;
}

/**
 * The search box (spec F2 §9 "Arama"): sends the visitor to `/arama?q=`. On the search page it
 * shows the current text.
 */
export function SearchBox({ className }: { className?: string }) {
  const { pathname } = useLocation();
  const [searchParams] = useSearchParams();
  const current = pathname === '/arama' ? (searchParams.get('q') ?? '') : '';

  // Re-created when the searched text changes, so the box shows it.
  return <SearchForm key={current} initial={current} className={className} />;
}

function SearchForm({ initial, className }: { initial: string; className?: string }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const id = useId();

  return (
    <form
      role="search"
      className={cn('flex items-center gap-2', className)}
      onSubmit={(event) => {
        event.preventDefault();
        const query = String(new FormData(event.currentTarget).get('q') ?? '').trim();
        if (query) {
          void navigate(searchPath(query));
        }
      }}
    >
      <label htmlFor={id} className="sr-only">
        {t('catalog.searchBox.label')}
      </label>
      <Input
        id={id}
        name="q"
        type="search"
        defaultValue={initial}
        maxLength={MAX_QUERY_LENGTH}
        placeholder={t('catalog.searchBox.placeholder')}
        className="h-10 min-w-0 flex-1"
        enterKeyHint="search"
      />
      <Button
        type="submit"
        variant="outline"
        size="icon"
        aria-label={t('catalog.searchBox.submit')}
      >
        <Search aria-hidden="true" />
      </Button>
    </form>
  );
}
