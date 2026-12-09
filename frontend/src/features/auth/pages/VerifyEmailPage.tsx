import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, ArrowRight, Check } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Trans, useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { errorMessageKey } from '@/shared/api/error-message-key';
import { applyFieldErrors } from '@/shared/api/field-errors';
import { useVerifyEmail } from '@/shared/api/generated/endpoints/auth/auth';
import { getProfileQueryKey } from '@/shared/api/generated/endpoints/me/me';
import { useAuthStore } from '@/shared/auth/auth-store';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { Alert, AlertDescription } from '@/shared/ui/alert';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { PasswordInput } from '@/shared/ui/password-input';
import { AuthPageHeader } from '../components/AuthPageHeader';
import { useLinkToken } from '../link-token';
import { verifyEmailSchema } from '../schemas';

type Failure = 'token' | { message: string };

export function VerifyEmailPage() {
  const { t } = useTranslation();
  const token = useLinkToken();
  const [verified, setVerified] = useState(false);

  if (!token) {
    return (
      <div className="flex flex-col gap-6">
        <AuthPageHeader
          eyebrow={t('auth.verifyEmail.eyebrow')}
          title={t('auth.verifyEmail.title')}
        />
        <Alert variant="destructive" role="alert">
          <AlertDescription>{t('auth.verifyEmail.missingToken')}</AlertDescription>
        </Alert>
        <BackToLogin />
      </div>
    );
  }
  if (verified) {
    return <VerifiedState />;
  }
  return <VerifyEmailForm token={token} onVerified={() => setVerified(true)} />;
}

function VerifyEmailForm({ token, onVerified }: { token: string; onVerified: () => void }) {
  const { t } = useTranslation();
  const fieldErrorText = useFieldErrorText();
  const queryClient = useQueryClient();
  const status = useAuthStore((state) => state.status);
  // gcTime 0 and reset(): the password must not linger in the MutationCache.
  const verifyEmail = useVerifyEmail({ mutation: { gcTime: 0 } });
  const [failure, setFailure] = useState<Failure | null>(null);
  const form = useForm({
    resolver: zodResolver(verifyEmailSchema),
    defaultValues: { password: '' },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async ({ password }) => {
    setFailure(null);
    try {
      await verifyEmail.mutateAsync({ data: { token, password } });
      if (status === 'authenticated') {
        await queryClient.invalidateQueries({ queryKey: getProfileQueryKey() });
      }
      onVerified();
    } catch (error) {
      if (applyFieldErrors(error, ['password'], form.setError)) {
        return;
      }
      // A wrong password and a bad link get the same answer; the link stays usable for a retry.
      setFailure(
        error instanceof ApiError && error.code === 'AUTH_TOKEN_INVALID'
          ? 'token'
          : { message: t(errorMessageKey(error)) },
      );
    } finally {
      verifyEmail.reset();
    }
  });

  return (
    <div className="flex flex-col gap-6">
      <AuthPageHeader
        eyebrow={t('auth.verifyEmail.eyebrow')}
        title={t('auth.verifyEmail.title')}
        lead={t('auth.verifyEmail.lead')}
      />
      {failure && (
        <Alert variant="destructive" role="alert">
          {failure === 'token' ? (
            <>
              <AlertDescription>{t('auth.verifyEmail.failed')}</AlertDescription>
              <AlertDescription className="text-ink">
                <Trans
                  i18nKey="auth.verifyEmail.forgotPassword"
                  components={{ a: <Link to="/sifremi-unuttum" /> }}
                />
              </AlertDescription>
            </>
          ) : (
            <AlertDescription>{failure.message}</AlertDescription>
          )}
        </Alert>
      )}
      <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
        <FormField label={t('auth.fields.password')} error={fieldErrorText(errors.password)}>
          {(control) => (
            <PasswordInput
              {...control}
              {...form.register('password')}
              autoComplete="current-password"
              placeholder={t('auth.fields.passwordPlaceholder')}
            />
          )}
        </FormField>
        <Button type="submit" size="lg" className="w-full" disabled={isSubmitting}>
          {failure ? t('common.retry') : t('auth.verifyEmail.submit')}
        </Button>
      </form>
      <BackToLogin />
    </div>
  );
}

/** Figma "E-postan doğrulandı" card. */
function VerifiedState() {
  const { t } = useTranslation();
  const signedIn = useAuthStore((state) => state.status === 'authenticated');

  return (
    <div className="flex flex-col gap-6">
      <span
        aria-hidden="true"
        className="inline-flex size-[52px] items-center justify-center rounded-control bg-sage text-ink"
      >
        <Check className="size-5" strokeWidth={1.75} />
      </span>
      <AuthPageHeader
        eyebrow={t('auth.verifyEmail.doneEyebrow')}
        title={t('auth.verifyEmail.doneTitle')}
        lead={signedIn ? t('auth.verifyEmail.doneTextSignedIn') : t('auth.verifyEmail.doneText')}
        focusOnMount
      />
      <Button asChild size="lg" className="w-full">
        <Link to={signedIn ? '/' : '/giris'}>
          {signedIn ? t('auth.verifyEmail.continue') : t('auth.verifyEmail.login')}
          <ArrowRight aria-hidden="true" data-icon="inline-end" />
        </Link>
      </Button>
    </div>
  );
}

function BackToLogin() {
  const { t } = useTranslation();

  return (
    <Link className="link-text inline-flex w-fit items-center gap-1.5 text-sm" to="/giris">
      <ArrowLeft aria-hidden="true" className="size-4" />
      {t('auth.backToLogin')}
    </Link>
  );
}
