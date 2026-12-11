import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';

/** The not-found page's content, for a category or product the API answered `404` for. */
export function CatalogNotFound() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('pages.notFound.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-section">{t('pages.notFound.title')}</h1>
      <p className="mb-4 text-muted-foreground">{t('catalog.notFound')}</p>
      <Link className="link-text" to="/">
        {t('nav.home')}
      </Link>
    </>
  );
}
