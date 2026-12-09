import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { errorMessageKey } from '@/shared/api/error-message-key';
import { applyFieldErrors } from '@/shared/api/field-errors';
import { useResetPassword } from '@/shared/api/generated/endpoints/auth/auth';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { Alert, AlertDescription } from '@/shared/ui/alert';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { PasswordInput } from '@/shared/ui/password-input';
import { AuthPageHeader } from '../components/AuthPageHeader';
import { useLinkToken } from '../link-token';
import { resetPasswordSchema } from '../schemas';

type Failure = 'token' | { message: string };

export function ResetPasswordPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const token = useLinkToken();
  const fieldErrorText = useFieldErrorText();
  // gcTime 0 and reset(): the password must not linger in the MutationCache.
  const resetPassword = useResetPassword({ mutation: { gcTime: 0 } });
  const [failure, setFailure] = useState<Failure | null>(token ? null : 'token');
  const form = useForm({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: { newPassword: '', confirmPassword: '' },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async ({ newPassword }) => {
    if (!token) {
      return;
    }
    setFailure(null);
    try {
      await resetPassword.mutateAsync({ data: { token, newPassword } });
      await navigate('/giris?reset=1', { replace: true });
    } catch (error) {
      if (applyFieldErrors(error, ['newPassword'], form.setError)) {
        return;
      }
      setFailure(
        error instanceof ApiError && error.code === 'AUTH_TOKEN_INVALID'
          ? 'token'
          : { message: t(errorMessageKey(error)) },
      );
    } finally {
      resetPassword.reset();
    }
  });

  return (
    <div className="flex flex-col gap-6">
      <AuthPageHeader
        eyebrow={t('auth.resetPassword.eyebrow')}
        title={t('auth.resetPassword.title')}
        lead={t('auth.resetPassword.lead')}
      />
      {failure && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>
            {failure === 'token'
              ? token
                ? t('auth.resetPassword.invalidLink')
                : t('auth.resetPassword.missingToken')
              : failure.message}{' '}
            {failure === 'token' && (
              <Link to="/sifremi-unuttum">{t('auth.resetPassword.requestNew')}</Link>
            )}
          </AlertDescription>
        </Alert>
      )}
      <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
        <FormField
          label={t('auth.resetPassword.newPassword')}
          hint={t('auth.fields.passwordHint')}
          error={fieldErrorText(errors.newPassword)}
        >
          {(control) => (
            <PasswordInput
              {...control}
              {...form.register('newPassword')}
              autoComplete="new-password"
              placeholder={t('auth.fields.newPasswordPlaceholder')}
              disabled={!token}
            />
          )}
        </FormField>
        <FormField
          label={t('auth.resetPassword.confirmPassword')}
          error={fieldErrorText(errors.confirmPassword)}
        >
          {(control) => (
            <PasswordInput
              {...control}
              {...form.register('confirmPassword')}
              autoComplete="new-password"
              placeholder={t('auth.resetPassword.confirmPlaceholder')}
              disabled={!token}
            />
          )}
        </FormField>
        <Button type="submit" size="lg" className="w-full" disabled={!token || isSubmitting}>
          {t('auth.resetPassword.submit')}
        </Button>
      </form>
    </div>
  );
}
