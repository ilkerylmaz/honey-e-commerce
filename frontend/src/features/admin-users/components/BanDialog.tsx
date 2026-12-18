import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import type { ActionNotice } from '@/shared/admin/action';
import { FormDialog } from '@/shared/admin/FormDialog';
import { applyFieldErrors } from '@/shared/api/field-errors';
import { useAdminBanUser } from '@/shared/api/generated/endpoints/admin-users/admin-users';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { useUserAction } from '../lib/use-user-action';
import { type BanForm, banSchema } from '../schemas';

type BanDialogProps = {
  id: string;
  onClose: () => void;
  onDone: (notice: ActionNotice) => void;
};

/** Asks for the reason, which only admins see (spec F5 §5.4). */
export function BanDialog({ id, onClose, onDone }: BanDialogProps) {
  const { t } = useTranslation();
  const run = useUserAction(id);
  const failureMessage = useFailureMessage();
  const errorText = useFieldErrorText();
  const ban = useAdminBanUser();
  const [error, setError] = useState<string | null>(null);

  const form = useForm<BanForm>({
    resolver: zodResolver(banSchema),
    defaultValues: { reason: '' },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async (data) => {
    setError(null);
    try {
      onDone(await run(() => ban.mutateAsync({ id, data }), t('adminUsers.ban.done')));
    } catch (failure) {
      if (!applyFieldErrors(failure, ['reason'], form.setError)) {
        setError(failureMessage(failure));
      }
    }
  });

  return (
    <FormDialog
      title={t('adminUsers.ban.title')}
      text={t('adminUsers.ban.text')}
      confirm={t('adminUsers.ban.confirm')}
      danger
      busy={isSubmitting}
      error={error}
      onSubmit={(event) => void onSubmit(event)}
      onClose={onClose}
    >
      <FormField
        label={t('adminUsers.ban.reason')}
        hint={t('adminUsers.ban.reasonHint')}
        error={errorText(errors.reason)}
      >
        {(control) => (
          <Input {...control} {...form.register('reason')} maxLength={500} autoComplete="off" />
        )}
      </FormField>
    </FormDialog>
  );
}
