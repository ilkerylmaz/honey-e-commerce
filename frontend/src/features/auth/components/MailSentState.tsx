import { ArrowLeft, Mail } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Alert, AlertDescription, AlertTitle } from '@/shared/ui/alert';
import { AuthPageHeader } from './AuthPageHeader';

type MailSentStateProps = {
  eyebrow: string;
  title: string;
  text: string;
  helpTitle: string;
  helpText: string;
  resendLabel: string;
};

/** "Check your inbox" screen after registration and after a password reset request. */
export function MailSentState({
  eyebrow,
  title,
  text,
  helpTitle,
  helpText,
  resendLabel,
}: MailSentStateProps) {
  const { t } = useTranslation();

  return (
    <div className="flex flex-col gap-6">
      <span
        aria-hidden="true"
        className="inline-flex size-10 items-center justify-center rounded-control bg-cream text-ink"
      >
        <Mail className="size-5" strokeWidth={1.5} />
      </span>
      <AuthPageHeader eyebrow={eyebrow} title={title} lead={text} focusOnMount />
      <Alert>
        <AlertTitle>{helpTitle}</AlertTitle>
        <AlertDescription>{helpText}</AlertDescription>
      </Alert>
      {/*
        Deliberately low-key and, for now, without an action (user decision 2026-12-09, spec F1 §9):
        a request needs a session (resend) or the address again (forgot password).
      */}
      <button
        type="button"
        className="inline-flex min-h-10 w-fit items-center text-sm text-muted-foreground underline decoration-line underline-offset-4 hover:text-ink"
      >
        {resendLabel}
      </button>
      <Link className="link-text inline-flex w-fit items-center gap-1.5 text-sm" to="/giris">
        <ArrowLeft aria-hidden="true" className="size-4" />
        {t('auth.backToLogin')}
      </Link>
    </div>
  );
}
