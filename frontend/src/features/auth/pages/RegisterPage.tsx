import { zodResolver } from '@hookform/resolvers/zod';
import { ArrowRight } from 'lucide-react';
import { type ReactNode, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { Trans, useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { errorMessageKey } from '@/shared/api/error-message-key';
import { applyFieldErrors } from '@/shared/api/field-errors';
import { useRegister } from '@/shared/api/generated/endpoints/auth/auth';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { Alert, AlertDescription } from '@/shared/ui/alert';
import { Button } from '@/shared/ui/button';
import { Checkbox } from '@/shared/ui/checkbox';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { PasswordInput } from '@/shared/ui/password-input';
import { AuthPageHeader } from '../components/AuthPageHeader';
import { MailSentState } from '../components/MailSentState';
import { registerSchema } from '../schemas';

const FIELDS = [
  'firstName',
  'lastName',
  'email',
  'password',
  'acceptMembershipAgreement',
  'acceptPrivacyNotice',
  'commercialMessageConsent',
] as const;

type ConsentField =
  'acceptMembershipAgreement' | 'acceptPrivacyNotice' | 'commercialMessageConsent';

export function RegisterPage() {
  const { t } = useTranslation();
  const fieldErrorText = useFieldErrorText();
  // gcTime 0 and reset(): the password must not linger in the MutationCache.
  const register = useRegister({ mutation: { gcTime: 0 } });
  const [formError, setFormError] = useState<string | null>(null);
  const [sentTo, setSentTo] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(registerSchema),
    defaultValues: {
      firstName: '',
      lastName: '',
      email: '',
      password: '',
      acceptMembershipAgreement: false,
      acceptPrivacyNotice: false,
      commercialMessageConsent: false,
    },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async (values) => {
    setFormError(null);
    try {
      await register.mutateAsync({ data: values });
      // 202 whether or not the address already has an account; registering does not sign in.
      setSentTo(values.email);
    } catch (error) {
      if (!applyFieldErrors(error, FIELDS, form.setError)) {
        setFormError(t(errorMessageKey(error)));
      }
    } finally {
      register.reset();
    }
  });

  if (sentTo) {
    return (
      <MailSentState
        eyebrow={t('auth.checkEmail.eyebrow')}
        title={t('auth.checkEmail.title')}
        text={t('auth.checkEmail.text', { email: sentTo })}
        helpTitle={t('auth.checkEmail.helpTitle')}
        helpText={t('auth.checkEmail.helpText')}
        resendLabel={t('auth.checkEmail.resend')}
      />
    );
  }

  const legalLink = (to: string) => (
    <Link className="link-text" to={to} target="_blank" rel="noopener" />
  );

  const consent = (name: ConsentField, label: ReactNode) => (
    <Controller
      control={form.control}
      name={name}
      render={({ field, fieldState }) => {
        const id = `register-${name}`;
        const errorText = fieldErrorText(fieldState.error);
        return (
          <div className="flex flex-col gap-1">
            <div className="flex items-start gap-3">
              <Checkbox
                id={id}
                ref={field.ref}
                name={field.name}
                checked={field.value}
                onCheckedChange={(checked) => field.onChange(checked === true)}
                onBlur={field.onBlur}
                className="mt-0.5"
                aria-invalid={errorText ? true : undefined}
                aria-describedby={errorText ? `${id}-error` : undefined}
              />
              <label htmlFor={id} className="text-sm text-muted-foreground">
                {label}
              </label>
            </div>
            {errorText && (
              <p id={`${id}-error`} className="pl-8 text-sm text-danger">
                {errorText}
              </p>
            )}
          </div>
        );
      }}
    />
  );

  return (
    <div className="flex flex-col gap-6">
      <AuthPageHeader
        eyebrow={t('auth.register.eyebrow')}
        title={t('auth.register.title')}
        lead={t('auth.register.lead')}
      />
      {formError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}
      <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
        <div className="grid gap-5 sm:grid-cols-2 sm:gap-3">
          <FormField label={t('auth.fields.firstName')} error={fieldErrorText(errors.firstName)}>
            {(control) => (
              <Input
                {...control}
                {...form.register('firstName')}
                autoComplete="given-name"
                placeholder={t('auth.fields.firstNamePlaceholder')}
              />
            )}
          </FormField>
          <FormField label={t('auth.fields.lastName')} error={fieldErrorText(errors.lastName)}>
            {(control) => (
              <Input
                {...control}
                {...form.register('lastName')}
                autoComplete="family-name"
                placeholder={t('auth.fields.lastNamePlaceholder')}
              />
            )}
          </FormField>
        </div>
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
        <FormField
          label={t('auth.fields.password')}
          hint={t('auth.fields.passwordHint')}
          error={fieldErrorText(errors.password)}
        >
          {(control) => (
            <PasswordInput
              {...control}
              {...form.register('password')}
              autoComplete="new-password"
              placeholder={t('auth.fields.newPasswordPlaceholder')}
            />
          )}
        </FormField>
        <fieldset className="flex flex-col gap-3">
          <legend className="sr-only">{t('auth.register.consents')}</legend>
          {consent(
            'acceptMembershipAgreement',
            <>
              <Trans
                i18nKey="auth.register.acceptMembershipAgreement"
                components={{ a: legalLink('/mesafeli-satis') }}
              />
              <span className="sr-only"> {t('auth.register.opensInNewTab')}</span>
            </>,
          )}
          {consent(
            'acceptPrivacyNotice',
            <>
              <Trans
                i18nKey="auth.register.acceptPrivacyNotice"
                components={{ a: legalLink('/kvkk') }}
              />
              <span className="sr-only"> {t('auth.register.opensInNewTab')}</span>
            </>,
          )}
          {consent('commercialMessageConsent', t('auth.register.commercialMessageConsent'))}
        </fieldset>
        <Button type="submit" size="lg" className="w-full" disabled={isSubmitting}>
          {t('auth.register.submit')}
          <ArrowRight aria-hidden="true" data-icon="inline-end" />
        </Button>
      </form>
      <p className="text-center text-sm text-muted-foreground">
        {t('auth.register.hasAccount')}{' '}
        <Link className="link-text ml-1" to="/giris">
          {t('auth.register.login')}
        </Link>
      </p>
    </div>
  );
}
