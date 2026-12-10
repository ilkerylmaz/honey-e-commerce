import { useTranslation } from 'react-i18next';

/** /urun/:slug: the product detail (spec F2 §9). Placeholder until 2.5 fills it in. */
export function ProductPage() {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t('catalog.product.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-section">{t('catalog.product.title')}</h1>
    </>
  );
}
