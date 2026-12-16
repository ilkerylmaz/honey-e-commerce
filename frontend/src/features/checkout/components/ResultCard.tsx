import { Check, type LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { cn } from '@/shared/lib/utils';

const TONES = {
  success: 'bg-sage text-forest',
  waiting: 'bg-honey/30 text-link',
  danger: 'bg-danger/10 text-danger',
  neutral: 'bg-cream text-muted-foreground',
} as const;

type ResultCardProps = {
  icon: LucideIcon;
  tone: keyof typeof TONES;
  orderNumber?: string;
  title: string;
  text: ReactNode;
  children?: ReactNode;
  actions: ReactNode;
};

/** How a payment ended (Figma "Sonuç kartı"). */
export function ResultCard({
  icon: Icon,
  tone,
  orderNumber,
  title,
  text,
  children,
  actions,
}: ResultCardProps) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col items-center gap-5 rounded-card border border-line bg-surface px-5 py-8 sm:px-12 sm:py-11">
      <span
        aria-hidden="true"
        className={cn('flex size-20 items-center justify-center rounded-full', TONES[tone])}
      >
        <Icon className="size-9" />
      </span>
      <div className="flex w-full flex-col items-center gap-2.5 text-center">
        {orderNumber && (
          <p className="eyebrow">{t('checkout.result.eyebrow', { number: orderNumber })}</p>
        )}
        <h1 className="text-[2.25rem] leading-[1.06] tracking-[-0.03em] text-balance text-ink sm:text-[3rem]">
          {title}
        </h1>
        <p className="max-w-full text-body break-words text-muted-foreground">{text}</p>
      </div>
      {children}
      <div className="flex w-full flex-col justify-center gap-3 sm:w-auto sm:flex-row sm:flex-wrap">
        {actions}
      </div>
    </section>
  );
}

type ResultDetailsProps = { danger?: boolean; children: ReactNode };

/** The box with the details. */
export function ResultDetails({ danger = false, children }: ResultDetailsProps) {
  return (
    <div
      className={cn(
        'flex w-full flex-col gap-3 rounded-[16px] border p-5',
        danger ? 'border-danger bg-danger/5' : 'border-line bg-paper',
      )}
    >
      {children}
    </div>
  );
}

type ResultPointProps = {
  title: string;
  text?: string;
  icon?: LucideIcon;
  state?: 'done' | 'current' | 'info' | 'next';
};

/** One line with a round mark: done by default. */
export function ResultPoint({ title, text, icon: Icon = Check, state = 'done' }: ResultPointProps) {
  return (
    <div className="flex items-start gap-3">
      <span
        aria-hidden="true"
        className={cn(
          'flex size-7 shrink-0 items-center justify-center rounded-full',
          state === 'done' && 'bg-forest text-paper',
          state === 'current' && 'bg-honey text-ink',
          state === 'info' && 'bg-cream text-link',
          state === 'next' && 'border-[1.5px] border-control bg-surface',
        )}
      >
        {state !== 'next' && <Icon className="size-4" />}
      </span>
      <div className="min-w-0">
        <p
          className={cn(
            'text-control font-semibold',
            state === 'next' ? 'text-muted-foreground' : 'text-ink',
          )}
        >
          {title}
        </p>
        {text && <p className="text-sm text-muted-foreground">{text}</p>}
      </div>
    </div>
  );
}
