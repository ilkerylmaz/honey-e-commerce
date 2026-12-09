import { zodResolver } from '@hookform/resolvers/zod';
import { ArrowLeft } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { errorMessageKey } from '@/shared/api/error-message-key';
import { applyFieldErrors } from '@/shared/api/field-errors';
import { useForgotPassword } from '@/shared/api/generated/endpoints/auth/auth';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { Alert, AlertDescription } from '@/shared/ui/alert';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { AuthPageHeader } from '../components/AuthPageHeader';
import { MailSentState } from '../components/MailSentState';
import { forgotPasswordSchema } from '../schemas';

export function ForgotPasswordPage() {
  const { t } = useTranslation();
  const fieldErrorText = useFieldErrorText();
  const forgotPassword = useForgotPassword();
  const [sent, setSent] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: { email: '' },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async (values) => {
    setFormError(null);
    try {
      await forgotPassword.mutateAsync({ data: values });
      // 202 for every address, registered or not.
      setSent(true);
    } catch (error) {
      if (!applyFieldErrors(error, ['email'], form.setError)) {
        setFormError(t(errorMessageKey(error)));
      }
    }
  });

  if (sent) {
    return (
      <MailSentState
        eyebrow={t('auth.forgotPassword.sentEyebrow')}
        title={t('auth.forgotPassword.sentTitle')}
        text={t('auth.forgotPassword.sentText')}
        helpTitle={t('auth.forgotPassword.helpTitle')}
        helpText={t('auth.forgotPassword.helpText')}
        resendLabel={t('auth.forgotPassword.resend')}
      />
    );
  }

  return (
    <div className="flex flex-col gap-6">
      <AuthPageHeader
        eyebrow={t('auth.forgotPassword.eyebrow')}
        title={t('auth.forgotPassword.title')}
        lead={t('auth.forgotPassword.lead')}
      />
      {formError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}
      <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
        <FormField label={t('auth.fields.email')} error={fieldErrorText(errors.email)}>
          {(control) => (
            <Input
              {...control}
              {...form.register('email')}
              type="email"
              autoComplete="email"
              inputMode="email"
              placeholder={t('auth.fields.emailPlaceholder')}
            />
          )}
        </FormField>
        <Button type="submit" size="lg" className="w-full" disabled={isSubmitting}>
          {t('auth.forgotPassword.submit')}
        </Button>
      </form>
      <Link className="link-text inline-flex w-fit items-center gap-1.5 text-sm" to="/giris">
        <ArrowLeft aria-hidden="true" className="size-4" />
        {t('auth.backToLogin')}
      </Link>
    </div>
  );
}
