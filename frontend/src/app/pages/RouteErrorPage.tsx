import { useTranslation } from 'react-i18next';

/** Shown when a route fails to load or render, e.g. a lazy chunk that is gone after a deploy. */
export function RouteErrorPage() {
  const { t } = useTranslation();

  return (
    <main className="mx-auto max-w-5xl p-6" role="alert">
      <h1 className="mb-2 text-2xl font-semibold">{t('pages.error.title')}</h1>
      <p className="text-muted-foreground">{t('pages.error.description')}</p>
    </main>
  );
}
