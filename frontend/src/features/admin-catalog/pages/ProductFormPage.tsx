import { useTranslation } from 'react-i18next';

/** /admin/urunler/yeni and /admin/urunler/:id: the product form (spec F2 §9). Placeholder until 2.6 fills it in. */
export function ProductFormPage() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('adminCatalog.productNew.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-section">{t('adminCatalog.productNew.title')}</h1>
    </>
  );
}
