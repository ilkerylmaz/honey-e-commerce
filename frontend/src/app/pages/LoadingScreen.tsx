import { useTranslation } from 'react-i18next';

export function LoadingScreen() {
  const { t } = useTranslation();

  return (
    <p className="p-6 text-muted-foreground" role="status">
      {t('common.loading')}
    </p>
  );
}
