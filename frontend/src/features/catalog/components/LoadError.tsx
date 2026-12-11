import { CircleAlert } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { Alert, AlertDescription, AlertTitle } from '@/shared/ui/alert';
import { Button } from '@/shared/ui/button';

type LoadErrorProps = {
  /** What could not be loaded, e.g. "Ürünler yüklenemedi." */
  title: string;
  error: unknown;
  onRetry: () => void;
};

/** A failed read: what failed, the reason from the ProblemDetail `code`, and a retry. */
export function LoadError({ title, error, onRetry }: LoadErrorProps) {
  const { t } = useTranslation();
  const failureMessage = useFailureMessage();

  return (
    <Alert variant="destructive" role="alert">
      <CircleAlert aria-hidden="true" />
      <AlertTitle>{title}</AlertTitle>
      <AlertDescription className="flex flex-col items-start gap-3">
        <p>{failureMessage(error)}</p>
        <Button variant="outline" onClick={onRetry}>
          {t('common.retry')}
        </Button>
      </AlertDescription>
    </Alert>
  );
}
