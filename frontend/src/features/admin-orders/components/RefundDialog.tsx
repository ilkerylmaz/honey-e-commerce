import { zodResolver } from '@hookform/resolvers/zod';
import { useId } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import type { ActionNotice } from '@/shared/admin/action';
import { Facts } from '@/shared/admin/Facts';
import { FormDialog } from '@/shared/admin/FormDialog';
import { applyFieldErrors } from '@/shared/api/field-errors';
import {
  useAdminCancelOrder,
  useAdminRefundOrder,
} from '@/shared/api/generated/endpoints/admin-payments/admin-payments';
import type { AdminOrderResponse, RefundResponse } from '@/shared/api/generated/model';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { formatPrice } from '@/shared/lib/money';
import { Checkbox } from '@/shared/ui/checkbox';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { Label } from '@/shared/ui/label';
import { useActionMessages } from '../lib/messages';
import { useRefreshOrder } from '../lib/use-refresh-order';
import { type RefundForm, refundSchema } from '../schemas';

type RefundDialogProps = {
  order: AdminOrderResponse;
  /** `cancel` before the parcel leaves, `refund` after it arrived. */
  step: 'cancel' | 'refund';
  card: string | null;
  onClose: () => void;
  onDone: (notice: ActionNotice) => void;
};

/** Gives all the money of an order back (spec F5 §5.3). */
export function RefundDialog({ order, step, card, onClose, onDone }: RefundDialogProps) {
  const { t } = useTranslation();
  const { number } = order;
  const restockId = useId();
  const refresh = useRefreshOrder(number);
  const messages = useActionMessages();
  const errorText = useFieldErrorText();
  const cancel = useAdminCancelOrder();
  const refund = useAdminRefundOrder();

  const form = useForm<RefundForm>({
    resolver: zodResolver(refundSchema),
    defaultValues: { reason: '', restock: false },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async ({ reason, restock }) => {
    let result: RefundResponse;
    try {
      result = await (step === 'cancel'
        ? cancel.mutateAsync({ number, data: { reason } })
        : refund.mutateAsync({ number, data: { reason, restock } }));
    } catch (failure) {
      if (applyFieldErrors(failure, ['reason', 'restock'], form.setError)) {
        return;
      }
      // Closes: the refund may have started, and the page shows whether it did.
      await refresh();
      onDone(messages.moneyFailure(failure));
      return;
    }
    await refresh();
    onDone(messages.refund(result, card));
  });

  return (
    <FormDialog
      title={t(`adminOrders.${step}.title`)}
      text={t(`adminOrders.${step}.text`)}
      confirm={t(`adminOrders.${step}.confirm`)}
      danger
      busy={isSubmitting}
      error={null}
      onSubmit={(event) => void onSubmit(event)}
      onClose={onClose}
    >
      <Facts
        items={[
          [
            t('adminOrders.refund.amount'),
            <strong key="a">{formatPrice(order.grandTotal)}</strong>,
          ],
          [t('adminOrders.refund.to'), card],
        ]}
      />
      <FormField
        label={t('adminOrders.refund.reason')}
        hint={t('adminOrders.refund.reasonHint')}
        error={errorText(errors.reason)}
      >
        {(control) => (
          <Input {...control} {...form.register('reason')} maxLength={500} autoComplete="off" />
        )}
      </FormField>
      {step === 'refund' && (
        <div className="flex items-start gap-3">
          <Controller
            control={form.control}
            name="restock"
            render={({ field }) => (
              <Checkbox
                id={restockId}
                aria-describedby={`${restockId}-hint`}
                checked={field.value}
                onBlur={field.onBlur}
                onCheckedChange={(checked) => field.onChange(checked === true)}
              />
            )}
          />
          <div className="flex flex-col gap-1">
            <Label htmlFor={restockId}>{t('adminOrders.refund.restock')}</Label>
            <p id={`${restockId}-hint`} className="text-label text-muted-foreground">
              {t('adminOrders.refund.restockHint')}
            </p>
          </div>
        </div>
      )}
    </FormDialog>
  );
}
