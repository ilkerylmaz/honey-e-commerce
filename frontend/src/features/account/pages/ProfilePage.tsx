import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { applyFieldErrors } from '@/shared/api/field-errors';
import {
  getProfileQueryKey,
  useProfile,
  useUpdateProfile,
} from '@/shared/api/generated/endpoints/me/me';
import type { ProfileResponse } from '@/shared/api/generated/model';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { formatPhone } from '@/shared/lib/phone';
import { Button } from '@/shared/ui/button';
import { Checkbox } from '@/shared/ui/checkbox';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { AccountSection } from '../components/AccountSection';
import { ErrorNotice, SuccessNotice } from '../components/Notice';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { profileSchema } from '../schemas';

const FIELDS = ['firstName', 'lastName', 'phone', 'commercialMessageConsent'] as const;

const formValues = (profile: ProfileResponse) => ({
  firstName: profile.firstName ?? '',
  lastName: profile.lastName ?? '',
  phone: formatPhone(profile.phone),
  commercialMessageConsent: profile.commercialMessageConsent,
});

/** /hesabim: name, phone and the commercial message consent. The e-mail cannot be changed. */
export function ProfilePage() {
  const { t } = useTranslation();
  const failureMessage = useFailureMessage();
  const profile = useProfile();

  return (
    <AccountSection title={t('account.profile.title')} lead={t('account.profile.lead')}>
      {profile.isPending ? (
        <LoadingScreen />
      ) : profile.isError ? (
        <ErrorNotice>{failureMessage(profile.error)}</ErrorNotice>
      ) : (
        <ProfileForm profile={profile.data} />
      )}
    </AccountSection>
  );
}

function ProfileForm({ profile }: { profile: ProfileResponse }) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const fieldErrorText = useFieldErrorText();
  const failureMessage = useFailureMessage();
  const updateProfile = useUpdateProfile();
  const [saved, setSaved] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(profileSchema),
    defaultValues: formValues(profile),
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async (values) => {
    setSaved(false);
    setFormError(null);
    try {
      // Every field is sent; phone "" clears the stored number (spec F1-auth §6.1).
      const updated = await updateProfile.mutateAsync({ data: values });
      queryClient.setQueryData(getProfileQueryKey(), updated);
      void queryClient.invalidateQueries({ queryKey: getProfileQueryKey() });
      form.reset(formValues(updated));
      setSaved(true);
    } catch (error) {
      if (!applyFieldErrors(error, FIELDS, form.setError)) {
        setFormError(failureMessage(error));
      }
    }
  });

  return (
    <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
      {saved && <SuccessNotice>{t('account.profile.saved')}</SuccessNotice>}
      {formError && <ErrorNotice>{formError}</ErrorNotice>}
      <div className="grid gap-5 sm:grid-cols-2 sm:gap-4">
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
      <FormField label={t('account.profile.email')} hint={t('account.profile.emailHint')}>
        {(control) => (
          <Input
            {...control}
            type="email"
            value={profile.email}
            readOnly
            className="bg-cream/60 text-muted-foreground focus-visible:border-control"
          />
        )}
      </FormField>
      <FormField
        label={t('account.profile.phone')}
        hint={t('account.profile.phoneHint')}
        error={fieldErrorText(errors.phone)}
      >
        {(control) => (
          <Input
            {...control}
            {...form.register('phone')}
            type="tel"
            autoComplete="tel-national"
            inputMode="tel"
            placeholder={t('account.profile.phonePlaceholder')}
          />
        )}
      </FormField>
      <Controller
        control={form.control}
        name="commercialMessageConsent"
        render={({ field }) => (
          <div className="flex items-start gap-3">
            <Checkbox
              id="profile-commercial-consent"
              ref={field.ref}
              name={field.name}
              checked={field.value}
              onCheckedChange={(checked) => field.onChange(checked === true)}
              onBlur={field.onBlur}
              className="mt-0.5"
            />
            <label htmlFor="profile-commercial-consent" className="text-sm text-muted-foreground">
              {t('account.profile.commercialMessageConsent')}
            </label>
          </div>
        )}
      />
      <Button type="submit" size="lg" className="self-start" disabled={isSubmitting}>
        {t('account.profile.submit')}
      </Button>
    </form>
  );
}
