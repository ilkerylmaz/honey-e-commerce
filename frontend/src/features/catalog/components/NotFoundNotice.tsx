import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { SearchBox } from './SearchBox';

/**
 * What every not-found page of the store shows: an unknown address, and a category or product the
 * API answered `404` for. `text` says what is missing.
 */
export function NotFoundNotice({ text }: { text: string }) {
  const { t } = useTranslation();

  return (
    <div className="flex flex-col items-start gap-5">
      <title>{`${t('pages.notFound.title')} · ${t('app.name')}`}</title>
      <div className="flex flex-col gap-2">
        <h1 className="text-section text-ink lg:text-page">{t('pages.notFound.title')}</h1>
        <p className="text-body text-muted-foreground">{text}</p>
      </div>
      <SearchBox className="w-full max-w-md" />
      <Link className="link-text" to="/">
        {t('nav.home')}
      </Link>
    </div>
  );
}
