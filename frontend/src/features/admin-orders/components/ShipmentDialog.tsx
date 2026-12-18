import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { type ActionNotice, isConflict } from '@/shared/admin/action';
import { FormDialog } from '@/shared/admin/FormDialog';
import { applyFieldErrors } from '@/shared/api/field-errors';
import {
  useAdminCorrectShipment,
  useAdminShipOrder,
} from '@/shared/api/generated/endpoints/admin-orders/admin-orders';
import type { OrderShipmentResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { useActionMessages } from '../lib/messages';
import { useRefreshOrder } from '../lib/use-refresh-order';
import { type ShipmentForm, shipmentSchema } from '../schemas';

type ShipmentDialogProps = {
  number: string;
  /** The shipment to correct; without it the order is handed to the carrier now. */
  shipment?: OrderShipmentResponse;
  onClose: () => void;
  onDone: (notice: ActionNotice) => void;
};

/** PREPARING → SHIPPED, or a correction that sends no new mail (spec F5 §5.2). */
export function ShipmentDialog({ number, shipment, onClose, onDone }: ShipmentDialogProps) {
  const { t } = useTranslation();
  const refresh = useRefreshOrder(number);
  const messages = useActionMessages();
  const failureMessage = useFailureMessage();
  const errorText = useFieldErrorText();
  const ship = useAdminShipOrder();
  const correct = useAdminCorrectShipment();
  const [error, setError] = useState<string | null>(null);
  const step = shipment ? 'correctShipment' : 'ship';

  const form = useForm<ShipmentForm>({
    resolver: zodResolver(shipmentSchema),
    defaultValues: {
      carrier: shipment?.carrier ?? '',
      trackingNumber: shipment?.trackingNumber ?? '',
    },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async (data) => {
    setError(null);
    try {
      await (shipment ? correct : ship).mutateAsync({ number, data });
    } catch (failure) {
      if (applyFieldErrors(failure, ['carrier', 'trackingNumber'], form.setError)) {
        return;
      }
      await refresh();
      if (isConflict(failure)) {
        onDone(messages.conflict(failure));
      } else {
        setError(failureMessage(failure));
      }
      return;
    }
    await refresh();
    onDone({ tone: 'success', text: t(`adminOrders.${step}.done`) });
  });

  return (
    <FormDialog
      title={t(`adminOrders.${step}.title`)}
      text={t(`adminOrders.${step}.text`)}
      confirm={t(`adminOrders.${step}.confirm`)}
      busy={isSubmitting}
      error={error}
      onSubmit={(event) => void onSubmit(event)}
      onClose={onClose}
    >
      <FormField label={t('adminOrders.ship.carrier')} error={errorText(errors.carrier)}>
        {(control) => <Input {...control} {...form.register('carrier')} autoComplete="off" />}
      </FormField>
      <FormField
        label={t('adminOrders.ship.trackingNumber')}
        error={errorText(errors.trackingNumber)}
      >
        {(control) => (
          <Input {...control} {...form.register('trackingNumber')} autoComplete="off" />
        )}
      </FormField>
    </FormDialog>
  );
}
