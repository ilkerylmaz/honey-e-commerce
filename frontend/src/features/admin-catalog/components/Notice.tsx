import { Check, RotateCw } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, AlertDescription } from '@/shared/ui/alert';
import { Button } from '@/shared/ui/button';

/** The sage "done" band with a check mark. Polite live region. */
export function SuccessNotice({ children }: { children: ReactNode }) {
  return (
    <Alert variant="success" role="status">
      <Check aria-hidden="true" className="text-forest" />
      <AlertDescription className="font-semibold text-ink">{children}</AlertDescription>
    </Alert>
  );
}

/** An error after an action. */
export function ErrorNotice({ children }: { children: ReactNode }) {
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{children}</AlertDescription>
    </Alert>
  );
}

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
