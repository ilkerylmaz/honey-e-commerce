import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';

export function NotFoundPage() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('pages.notFound.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-2xl font-semibold">{t('pages.notFound.title')}</h1>
      <p className="mb-4 text-muted-foreground">{t('pages.notFound.description')}</p>
      <Link className="underline underline-offset-4" to="/">
        {t('nav.home')}
      </Link>
    </>
  );
}
