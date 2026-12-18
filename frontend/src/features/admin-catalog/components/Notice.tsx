import { RotateCw } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Alert, AlertDescription } from '@/shared/ui/alert';
import { Button } from '@/shared/ui/button';

/**
 * `409 CONCURRENT_MODIFICATION`: the record changed after it was read. Saving again would fail
 * the same way, so the admin reloads it first (spec F2 §9 "sayfayı yenile").
 */
export function ConflictNotice({ onReload }: { onReload: () => void }) {
  const { t } = useTranslation();
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription className="flex flex-col gap-3">
        <span>
          {t('errors.CONCURRENT_MODIFICATION')} {t('adminCatalog.reloadHint')}
        </span>
        <Button type="button" variant="outline" className="self-start" onClick={onReload}>
          <RotateCw aria-hidden="true" data-icon="inline-start" />
          {t('adminCatalog.reload')}
        </Button>
      </AlertDescription>
    </Alert>
  );
}
