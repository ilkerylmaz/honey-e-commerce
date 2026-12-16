import { Check } from 'lucide-react';
import { Fragment } from 'react';
import { useTranslation } from 'react-i18next';
import { cn } from '@/shared/lib/utils';

const STEPS = ['address', 'summary', 'payment'] as const;

/** Adres · Özet · Ödeme. `current` is 1 to 3; 4 once everything is done. */
export function CheckoutSteps({ current }: { current: 1 | 2 | 3 | 4 }) {
  const { t } = useTranslation();

  return (
    <ol
      aria-label={t('checkout.steps.label')}
      className="flex items-center gap-2 rounded-[16px] border border-line bg-surface px-3 py-3.5 sm:gap-3 sm:px-5"
    >
      {STEPS.map((step, index) => {
        const number = index + 1;
        const done = number < current;
        const active = number === current;
        return (
          <Fragment key={step}>
            {index > 0 && (
              <li
                aria-hidden="true"
                className={cn('h-0.5 min-w-2 flex-1', number <= current ? 'bg-forest' : 'bg-line')}
              />
            )}
            <li
              aria-current={active ? 'step' : undefined}
              className={cn(
                'flex items-center gap-2 text-sm font-semibold sm:text-[0.9375rem]',
                done || active ? 'text-ink' : 'text-muted-foreground',
              )}
            >
              <span
                aria-hidden="true"
                className={cn(
                  'flex size-7 shrink-0 items-center justify-center rounded-full text-[0.8125rem]',
                  done && 'bg-forest text-paper',
                  active && 'bg-honey',
                  !done && !active && 'border border-control bg-surface',
                )}
              >
                {done ? <Check className="size-4" strokeWidth={2.5} /> : number}
              </span>
              {t(`checkout.steps.${step}`)}
              {done && <span className="sr-only">({t('checkout.steps.done')})</span>}
            </li>
          </Fragment>
        );
      })}
    </ol>
  );
}
