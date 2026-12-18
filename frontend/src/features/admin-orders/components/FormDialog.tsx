import type { FormEvent, ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/shared/ui/button';
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/shared/ui/dialog';
import { ErrorNotice } from '@/shared/ui/notice';

type FormDialogProps = {
  title: string;
  text: ReactNode;
  confirm: string;
  danger?: boolean;
  busy: boolean;
  error: string | null;
  onSubmit: (event: FormEvent<HTMLFormElement>) => void;
  onClose: () => void;
  children: ReactNode;
};

/** A step that needs more than a yes. Cannot be closed while the request runs. */
export function FormDialog({
  title,
  text,
  confirm,
  danger = false,
  busy,
  error,
  onSubmit,
  onClose,
  children,
}: FormDialogProps) {
  const { t } = useTranslation();

  return (
    <Dialog open onOpenChange={(open) => !open && !busy && onClose()}>
      <DialogContent
        showCloseButton={false}
        className="max-h-[calc(100dvh-2rem)] gap-5 overflow-y-auto rounded-card p-5 sm:max-w-lg md:p-6"
      >
        <DialogHeader>
          <DialogTitle className="font-heading text-2xl font-normal text-ink">{title}</DialogTitle>
          <DialogDescription>{text}</DialogDescription>
        </DialogHeader>
        {error && <ErrorNotice>{error}</ErrorNotice>}
        <form className="flex flex-col gap-5" noValidate onSubmit={onSubmit}>
          {children}
          <DialogFooter className="mx-0 mb-0 rounded-none border-0 bg-transparent p-0">
            <DialogClose asChild>
              <Button type="button" variant="outline" disabled={busy}>
                {t('adminOrders.dialog.back')}
              </Button>
            </DialogClose>
            <Button type="submit" variant={danger ? 'danger' : 'default'} disabled={busy}>
              {busy ? t('adminOrders.dialog.busy') : confirm}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
