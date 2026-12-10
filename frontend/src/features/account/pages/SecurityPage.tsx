import { zodResolver } from '@hookform/resolvers/zod';
import { type ReactNode, useEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import { applyFieldErrors } from '@/shared/api/field-errors';
import { useLogoutAll } from '@/shared/api/generated/endpoints/auth/auth';
import { useChangePassword, useDeleteAccount } from '@/shared/api/generated/endpoints/me/me';
import { forgetSession, signOut } from '@/shared/auth/session';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { PasswordInput } from '@/shared/ui/password-input';
import { AccountSection } from '../components/AccountSection';
import { ErrorNotice, SuccessNotice } from '../components/Notice';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { accountDeletionSchema, changePasswordSchema } from '../schemas';

/** /hesabim/guvenlik: change the password, sign out everywhere, delete the account. */
export function SecurityPage() {
  const { t } = useTranslation();

  return (
    <AccountSection title={t('account.security.title')} lead={t('account.security.lead')}>
      <ChangePasswordForm />
      <LogoutAllSection />
      <AccountDeletionSection />
    </AccountSection>
  );
}

function ChangePasswordForm() {
  const { t } = useTranslation();
  const fieldErrorText = useFieldErrorText();
  const failureMessage = useFailureMessage();
  // gcTime 0 and reset(): the passwords must not linger in the MutationCache.
  const changePassword = useChangePassword({ mutation: { gcTime: 0 } });
  const [changed, setChanged] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async ({ currentPassword, newPassword }) => {
    setChanged(false);
    setFormError(null);
    try {
      // 204: this device keeps its session, the other devices' sessions end (spec F1-auth §6.1).
      await changePassword.mutateAsync({ data: { currentPassword, newPassword } });
      form.reset();
      setChanged(true);
    } catch (error) {
      if (error instanceof ApiError && error.code === 'AUTH_CURRENT_PASSWORD_INCORRECT') {
        form.setError(
          'currentPassword',
          { type: 'server', message: error.code },
          { shouldFocus: true },
        );
      } else if (!applyFieldErrors(error, ['currentPassword', 'newPassword'], form.setError)) {
        setFormError(failureMessage(error));
      }
    } finally {
      changePassword.reset();
    }
  });

  return (
    <form
      className="flex max-w-[460px] flex-col gap-5"
      noValidate
      onSubmit={(event) => void onSubmit(event)}
    >
      {changed && <SuccessNotice>{t('account.security.changed')}</SuccessNotice>}
      {formError && <ErrorNotice>{formError}</ErrorNotice>}
      <FormField
        label={t('account.security.currentPassword')}
        error={fieldErrorText(errors.currentPassword)}
      >
        {(control) => (
          <PasswordInput
            {...control}
            {...form.register('currentPassword')}
            autoComplete="current-password"
            placeholder={t('account.security.currentPasswordPlaceholder')}
          />
        )}
      </FormField>
      <FormField
        label={t('account.security.newPassword')}
        hint={t('auth.fields.passwordHint')}
        error={fieldErrorText(errors.newPassword)}
      >
        {(control) => (
          <PasswordInput
            {...control}
            {...form.register('newPassword')}
            autoComplete="new-password"
            placeholder={t('auth.fields.newPasswordPlaceholder')}
          />
        )}
      </FormField>
      <FormField
        label={t('account.security.confirmPassword')}
        error={fieldErrorText(errors.confirmPassword)}
      >
        {(control) => (
          <PasswordInput
            {...control}
            {...form.register('confirmPassword')}
            autoComplete="new-password"
            placeholder={t('account.security.confirmPlaceholder')}
          />
        )}
      </FormField>
      <Button type="submit" size="lg" className="self-start" disabled={isSubmitting}>
        {t('account.security.submit')}
      </Button>
    </form>
  );
}

function SubSection({
  id,
  title,
  text,
  children,
}: {
  id: string;
  title: string;
  text: string;
  children: ReactNode;
}) {
  return (
    <section aria-labelledby={id} className="flex flex-col gap-3 border-t border-line pt-6">
      <h3 id={id} className="text-[1.5rem] leading-tight text-ink">
        {title}
      </h3>
      <p className="max-w-[60ch] text-body text-muted-foreground">{text}</p>
      {children}
    </section>
  );
}

function LogoutAllSection() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const failureMessage = useFailureMessage();
  const logoutAll = useLogoutAll();
  const [error, setError] = useState<string | null>(null);
  const endSessionOnLeave = useRef(false);

  // Runs after the next route has been committed, never while this protected page is shown.
  useEffect(
    () => () => {
      if (endSessionOnLeave.current) {
        forgetSession();
      }
    },
    [],
  );

  const onClick = async () => {
    setError(null);
    try {
      await logoutAll.mutateAsync();
    } catch (failure) {
      setError(failureMessage(failure));
      return;
    }
    // The server has revoked every session and deleted this device's cookie. Leave first and end
    // the local session when this page unmounts (see the effect above): by then the login page
    // has replaced the protected one, so RequireAuth cannot redirect to /giris?next=... instead.
    // The login page accepts this arrival although the session is still open at that moment.
    endSessionOnLeave.current = true;
    await navigate('/giris', { replace: true, state: { notice: 'signedOutEverywhere' } });
  };

  return (
    <SubSection
      id="security-logout-all"
      title={t('account.security.logoutAll.title')}
      text={t('account.security.logoutAll.text')}
    >
      {error && <ErrorNotice>{error}</ErrorNotice>}
      <Button
        type="button"
        variant="outline"
        size="lg"
        className="self-start"
        disabled={logoutAll.isPending}
        onClick={() => void onClick()}
      >
        {t('account.security.logoutAll.submit')}
      </Button>
    </SubSection>
  );
}

function AccountDeletionSection() {
  const { t } = useTranslation();
  const [confirming, setConfirming] = useState(false);

  return (
    <SubSection
      id="security-deletion"
      title={t('account.security.deletion.title')}
      text={t('account.security.deletion.text')}
    >
      {confirming ? (
        <AccountDeletionConfirm onCancel={() => setConfirming(false)} />
      ) : (
        <Button
          type="button"
          variant="danger"
          size="lg"
          className="self-start"
          onClick={() => setConfirming(true)}
        >
          {t('account.security.deletion.start')}
        </Button>
      )}
    </SubSection>
  );
}

function AccountDeletionConfirm({ onCancel }: { onCancel: () => void }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const fieldErrorText = useFieldErrorText();
  const failureMessage = useFailureMessage();
  // gcTime 0 and reset(): the password must not linger in the MutationCache.
  const deleteAccount = useDeleteAccount({ mutation: { gcTime: 0 } });
  const [formError, setFormError] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(accountDeletionSchema),
    defaultValues: { password: '' },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async ({ password }) => {
    setFormError(null);
    try {
      await deleteAccount.mutateAsync({ data: { password } });
    } catch (error) {
      if (error instanceof ApiError && error.code === 'AUTH_CURRENT_PASSWORD_INCORRECT') {
        form.setError('password', { type: 'server', message: error.code }, { shouldFocus: true });
      } else if (!applyFieldErrors(error, ['password'], form.setError)) {
        setFormError(failureMessage(error));
      }
      return;
    } finally {
      deleteAccount.reset();
    }
    // Leave the protected page first, so the guard does not send us to the login page; then
    // end the session. The /me answer cannot clear the cross-origin cookie, /auth/logout does
    // (spec F1-auth §6.1). A failed logout is shown by SignOutNotice.
    await navigate('/', { replace: true, state: { notice: 'accountDeleted' } });
    await signOut().catch(() => {});
  });

  return (
    <form
      className="flex max-w-[460px] flex-col gap-4 rounded-card border border-danger/30 bg-danger/5 p-5"
      noValidate
      aria-labelledby="security-deletion-confirm"
      onSubmit={(event) => void onSubmit(event)}
    >
      <h4 id="security-deletion-confirm" className="font-heading text-[1.25rem] text-ink">
        {t('account.security.deletion.confirmTitle')}
      </h4>
      <p className="text-sm text-muted-foreground">{t('account.security.deletion.confirmText')}</p>
      {formError && <ErrorNotice>{formError}</ErrorNotice>}
      <FormField
        label={t('account.security.deletion.password')}
        error={fieldErrorText(errors.password)}
      >
        {(control) => (
          <PasswordInput
            {...control}
            {...form.register('password')}
            autoComplete="current-password"
            placeholder={t('auth.fields.passwordPlaceholder')}
            // The step opens on request, so the field it asks for takes the focus.
            // eslint-disable-next-line jsx-a11y/no-autofocus
            autoFocus
          />
        )}
      </FormField>
      <div className="flex flex-wrap gap-3">
        <Button type="button" variant="outline" size="lg" onClick={onCancel}>
          {t('account.security.deletion.cancel')}
        </Button>
        <Button type="submit" variant="danger" size="lg" disabled={isSubmitting}>
          {t('account.security.deletion.confirm')}
        </Button>
      </div>
    </form>
  );
}
