import { useTranslation } from 'react-i18next';
import { LegalDocument } from '../components/LegalDocument';

/** `/mesafeli-satis`: both documents of a sale, without an order in them (spec F4 §9). */
export function DistanceSalesPage() {
  const { t } = useTranslation();
  return (
    <article className="flex max-w-3xl flex-col gap-10">
      <title>{`${t('pages.distanceSales.title')} · ${t('app.name')}`}</title>
      <div className="flex flex-col gap-5">
        <h1 className="text-section text-ink">{t('pages.distanceSales.title')}</h1>
        <LegalDocument name="distanceSales" />
      </div>
      <div className="flex flex-col gap-5">
        <h2 className="text-section text-ink">{t('legal.preInformation.title')}</h2>
        <LegalDocument name="preInformation" />
      </div>
    </article>
  );
}
