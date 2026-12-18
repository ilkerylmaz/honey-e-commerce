import { type ReactNode, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/shared/ui/alert-dialog';
import { Button } from '@/shared/ui/button';
import { ErrorNotice } from '@/shared/ui/notice';

type ConfirmDialogProps = {
  title: string;
  text: ReactNode;
  confirm: string;
  danger?: boolean;
  /** Closes the dialog itself when it is done. What it throws is shown here. */
  onConfirm: () => Promise<void>;
  onClose: () => void;
};

/** Asks before a step that cannot be taken back. Stays open while the request runs. */
export function ConfirmDialog({
  title,
  text,
  confirm,
  danger = false,
  onConfirm,
  onClose,
}: ConfirmDialogProps) {
  const { t } = useTranslation();
  const failureMessage = useFailureMessage();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const run = async () => {
    setBusy(true);
    setError(null);
    try {
      await onConfirm();
    } catch (failure) {
      setError(failure);
    } finally {
      setBusy(false);
    }
  };

  return (
    <AlertDialog open onOpenChange={(open) => !open && !busy && onClose()}>
      <AlertDialogContent className="data-[size=default]:sm:max-w-md">
        <AlertDialogHeader>
          <AlertDialogTitle>{title}</AlertDialogTitle>
          <AlertDialogDescription>{text}</AlertDialogDescription>
        </AlertDialogHeader>
        {error !== null && <ErrorNotice>{failureMessage(error)}</ErrorNotice>}
        <AlertDialogFooter>
          <AlertDialogCancel disabled={busy}>{t('adminOrders.dialog.back')}</AlertDialogCancel>
          {/* Not AlertDialogAction, which closes at once: an error is shown here. */}
          <Button
            type="button"
            variant={danger ? 'danger' : 'default'}
            disabled={busy}
            onClick={() => void run()}
          >
            {busy ? t('adminOrders.dialog.busy') : confirm}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
