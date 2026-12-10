import { useTranslation } from 'react-i18next';

/** /admin/kategoriler: category management (spec F2 §9). Placeholder until 2.6 fills it in. */
export function CategoriesPage() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('adminCatalog.categories.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-section">{t('adminCatalog.categories.title')}</h1>
    </>
  );
}
