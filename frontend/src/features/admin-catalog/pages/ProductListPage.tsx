import { useTranslation } from 'react-i18next';

/** /admin/urunler: the admin product list (spec F2 §9). Placeholder until 2.6 fills it in. */
export function ProductListPage() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('adminCatalog.products.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-section">{t('adminCatalog.products.title')}</h1>
    </>
  );
}
