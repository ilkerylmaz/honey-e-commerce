import { useTranslation } from 'react-i18next';
import { NotFoundNotice } from '@/features/catalog/components/NotFoundNotice';

export function NotFoundPage() {
  const { t } = useTranslation();

  return <NotFoundNotice text={t('pages.notFound.description')} />;
}
