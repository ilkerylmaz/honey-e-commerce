import { useTranslation } from 'react-i18next';

export type PlaceholderTitleKey = `pages.${'home' | 'login' | 'account' | 'admin'}.title`;

export function PlaceholderPage({ titleKey }: { titleKey: PlaceholderTitleKey }) {
  const { t } = useTranslation();

  return (
    <>
      <title>{`${t(titleKey)} · ${t('app.name')}`}</title>
      <h1 className="mb-2 text-2xl font-semibold">{t(titleKey)}</h1>
      <p className="text-muted-foreground">{t('pages.placeholder')}</p>
    </>
  );
}
