import { Mail, RefreshCw } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useProfile } from '@/shared/api/generated/endpoints/me/me';
import { useResendVerificationMail } from '@/shared/auth/use-resend-verification';
import { Button } from '@/shared/ui/button';

/** Why the checkout cannot go on yet (Figma "E-posta doğrulama uyarısı"). */
export function EmailUnverifiedNotice({ id, email }: { id: string; email: string }) {
  const { t } = useTranslation();
  const resend = useResendVerificationMail();
  // The link in the mail opens another tab; coming back here asks again at once.
  useProfile({ query: { refetchOnWindowFocus: 'always' } });

  return (
    <section
      aria-labelledby={`${id}-title`}
      className="flex items-start gap-4 rounded-[16px] border-[1.5px] border-honey bg-honey/15 p-5"
    >
      <span
        aria-hidden="true"
        className="flex size-11 shrink-0 items-center justify-center rounded-full bg-honey text-ink"
      >
        <Mail className="size-5.5" strokeWidth={1.75} />
      </span>
      <div className="flex min-w-0 flex-1 flex-col items-start gap-1.5">
        <h2 id={`${id}-title`} className="font-sans text-[1.0625rem] font-semibold text-ink">
          {t('checkout.unverified.title')}
        </h2>
        <p id={id} className="text-control break-words text-muted-foreground">
          {t('checkout.unverified.text', { email })}
        </p>
        <Button
          variant="outline"
          size="lg"
          className="mt-1.5 h-auto min-h-12 max-w-full py-2 whitespace-normal"
          disabled={resend.isPending}
          onClick={resend.send}
        >
          <RefreshCw aria-hidden="true" data-icon="inline-start" />
          {resend.isPending ? t('layout.emailBanner.sending') : t('checkout.unverified.resend')}
        </Button>
        <p role="status" className="text-sm text-ink">
          {resend.feedback}
        </p>
      </div>
    </section>
  );
}
