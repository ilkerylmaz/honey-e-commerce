import { Check } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useRouteNotice } from '@/shared/lib/use-route-notice';
import { Alert, AlertDescription } from '@/shared/ui/alert';

const NOTICES = { accountDeleted: 'layout.notices.accountDeleted' } as const;
const NAMES = Object.keys(NOTICES) as (keyof typeof NOTICES)[];

/**
 * A message a page leaves for the next store page through navigation state, e.g. after the
 * account was deleted: `navigate('/', { state: { notice: 'accountDeleted' } })`. Shown once.
 */
export function RouteNotice() {
  const { t } = useTranslation();
  const name = useRouteNotice(NAMES);

  if (!name) {
    return null;
  }

  return (
    <div className="mx-auto w-full max-w-[1440px] px-4 pt-4 md:px-16">
      <Alert variant="success" role="status">
        <Check aria-hidden="true" className="text-forest" />
        <AlertDescription className="font-semibold text-ink">{t(NOTICES[name])}</AlertDescription>
      </Alert>
    </div>
  );
}
