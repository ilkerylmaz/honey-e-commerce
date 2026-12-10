import { useTranslation } from 'react-i18next';

/** /arama?q=: search results (spec F2 §9). Placeholder until 2.5 fills it in. */
export function SearchPage() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('catalog.search.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-section">{t('catalog.search.title')}</h1>
    </>
  );
}
