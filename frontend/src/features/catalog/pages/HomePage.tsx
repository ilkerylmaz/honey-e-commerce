import { useTranslation } from 'react-i18next';

/** /: the storefront home page (spec F2 §9). Placeholder until 2.5 fills it in. */
export function HomePage() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('pages.home.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-section">{t('pages.home.title')}</h1>
    </>
  );
}
