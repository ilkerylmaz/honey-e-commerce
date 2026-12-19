import { History } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { adminHistoryPath } from './paths';

type HistoryLinkProps =
  | { type: 'ORDER' | 'PRODUCT' | 'USER'; id: string }
  // They exist only once.
  | { type: 'SHIPPING_SETTINGS'; id?: undefined };

/** From an entity's page to what admins changed on it; nothing without `audit:read` (spec F5 §9). */
export function HistoryLink({ type, id }: HistoryLinkProps) {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  if (!profile?.permissions.includes('audit:read')) {
    return null;
  }
  return (
    <Link
      className="link-text inline-flex items-center gap-1.5 text-sm"
      to={adminHistoryPath(type, id)}
    >
      <History aria-hidden="true" className="size-4" />
      {t('admin.history')}
    </Link>
  );
}
