import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { ArrowRight } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { errorMessageKey } from '@/shared/api/error-message-key';
import { applyFieldErrors } from '@/shared/api/field-errors';
import { useLogin } from '@/shared/api/generated/endpoints/auth/auth';
import { signIn } from '@/shared/auth/session';
import { addFavoriteAfterSignIn, safeFavoriteId } from '@/shared/favorites/favorites';
import { useRouteNotice } from '@/shared/lib/use-route-notice';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { Alert, AlertDescription } from '@/shared/ui/alert';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { PasswordInput } from '@/shared/ui/password-input';
import { AuthPageHeader } from '../components/AuthPageHeader';
import { SIGNED_OUT_EVERYWHERE } from '../guards';
import { safeNextPath } from '@/shared/auth/next-path';
import { loginSchema } from '../schemas';

const NOTICES = [SIGNED_OUT_EVERYWHERE];

export function LoginPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [searchParams] = useSearchParams();
  const fieldErrorText = useFieldErrorText();
  // Sent by the account's security page after signing out on every device.
  const notice = useRouteNotice(NOTICES);
  // gcTime 0 and reset(): the password and the token must not linger in the MutationCache.
  const login = useLogin({ mutation: { gcTime: 0 } });
  const [formError, setFormError] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async (values) => {
    setFormError(null);
    try {
      const { accessToken } = await login.mutateAsync({ data: values });
      if (!accessToken) {
        throw new ApiError(500, undefined);
      }
      signIn(accessToken);
      // Sent by the heart a guest pressed.
      const favorite = safeFavoriteId(searchParams.get('favorite'));
      if (favorite) {
        await addFavoriteAfterSignIn(queryClient, favorite);
      }
      await navigate(safeNextPath(searchParams.get('next')) ?? '/', { replace: true });
    } catch (error) {
      if (applyFieldErrors(error, ['email', 'password'], form.setError)) {
        return;
      }
      if (error instanceof ApiError && error.code === 'AUTH_TOO_MANY_ATTEMPTS') {
        const seconds = error.retryAfterSeconds;
        setFormError(
          seconds
            ? t('auth.login.lockedFor', { count: Math.max(1, Math.ceil(seconds / 60)) })
            : t(errorMessageKey(error)),
        );
        return;
      }
      setFormError(t(errorMessageKey(error)));
    } finally {
      login.reset();
    }
  });

  return (
    <div className="flex flex-col gap-6">
      <AuthPageHeader
        eyebrow={t('auth.login.eyebrow')}
        title={t('auth.login.title')}
        lead={t('auth.login.lead')}
      />
      {searchParams.get('reset') === '1' && (
        <Alert variant="success" role="status">
          <AlertDescription className="text-ink">
            {t('auth.login.passwordResetDone')}
          </AlertDescription>
        </Alert>
      )}
      {notice === SIGNED_OUT_EVERYWHERE && (
        <Alert variant="success" role="status">
          <AlertDescription className="text-ink">
            {t('auth.login.signedOutEverywhere')}
          </AlertDescription>
        </Alert>
      )}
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
        <Link className="link-text -mt-1 self-end text-sm" to="/sifremi-unuttum">
          {t('auth.login.forgotPassword')}
        </Link>
        <Button type="submit" size="lg" className="w-full" disabled={isSubmitting}>
          {t('auth.login.submit')}
          <ArrowRight aria-hidden="true" data-icon="inline-end" />
        </Button>
      </form>
      <p className="text-center text-sm text-muted-foreground">
        {t('auth.login.noAccount')}{' '}
        <Link className="link-text ml-1" to="/kayit">
          {t('auth.login.register')}
        </Link>
      </p>
    </div>
  );
}
