import { useTranslation } from 'react-i18next';

/** /kategori/:slug: one category's products with filters (spec F2 §9). Placeholder until 2.5 fills it in. */
export function CategoryPage() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('catalog.category.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-section">{t('catalog.category.title')}</h1>
    </>
  );
}
