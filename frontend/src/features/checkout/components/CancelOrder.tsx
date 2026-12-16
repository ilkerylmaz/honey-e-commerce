import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { getGetCartQueryKey } from '@/shared/api/generated/endpoints/cart/cart';
import {
  getGetOrderQueryKey,
  useCancelOrder,
} from '@/shared/api/generated/endpoints/orders/orders';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/shared/ui/alert-dialog';
import { Button } from '@/shared/ui/button';
import { ErrorNotice } from '@/shared/ui/notice';
import { CART_PATH } from '../lib/paths';

/** "Vazgeç": gives the order up after asking, and goes back to the cart, which is as it was. */
export function CancelOrder({ number, disabled }: { number: string; disabled: boolean }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const [open, setOpen] = useState(false);
  const cancel = useCancelOrder();

  const giveUp = async () => {
    try {
      await cancel.mutateAsync({ number });
    } catch {
      // Shown from cancel.error. Perhaps the order was paid or ran out in the meantime.
      void queryClient.invalidateQueries({ queryKey: getGetOrderQueryKey(number) });
      return;
    }
    void queryClient.invalidateQueries({ queryKey: getGetCartQueryKey() });
    await navigate(CART_PATH);
    queryClient.removeQueries({ queryKey: getGetOrderQueryKey(number) });
  };

  return (
    <AlertDialog open={open} onOpenChange={setOpen}>
      <AlertDialogTrigger asChild>
        <Button type="button" variant="outline" size="lg" className="sm:w-35" disabled={disabled}>
          {t('checkout.card.cancel')}
        </Button>
      </AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>{t('checkout.card.cancelTitle')}</AlertDialogTitle>
          <AlertDialogDescription>{t('checkout.card.cancelText')}</AlertDialogDescription>
        </AlertDialogHeader>
        {cancel.error && <ErrorNotice>{failureMessage(cancel.error)}</ErrorNotice>}
        <AlertDialogFooter>
          <AlertDialogCancel>{t('checkout.card.cancelKeep')}</AlertDialogCancel>
          {/* Not AlertDialogAction, which closes at once: an error is shown here. */}
          <Button
            type="button"
            variant="danger"
            disabled={cancel.isPending}
            onClick={() => void giveUp()}
          >
            {t('checkout.card.cancelConfirm')}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
