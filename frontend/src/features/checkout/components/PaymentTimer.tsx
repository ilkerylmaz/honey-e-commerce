import { Clock } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { formatTimeLeft } from '@/shared/lib/use-time-left';

/** How long the order is kept (Figma "Kalan süre sayacı"). */
export function PaymentTimer({ left, total }: { left: number; total: number }) {
  const { t } = useTranslation();
  const percent = total > 0 ? Math.min(100, (left / total) * 100) : 0;

  return (
    <section
      aria-label={t('checkout.card.timerTitle')}
      className="flex flex-col gap-3.5 rounded-[20px] bg-forest p-5"
    >
      <div className="flex items-center gap-4">
        <span
          aria-hidden="true"
          className="flex size-11 shrink-0 items-center justify-center rounded-full bg-honey text-ink"
        >
          <Clock className="size-5.5" strokeWidth={1.75} />
        </span>
        <div className="flex min-w-0 flex-1 flex-col gap-0.5">
          <p className="font-semibold text-paper">{t('checkout.card.timerTitle')}</p>
          <p className="text-sm text-sage">{t('checkout.card.timerText')}</p>
        </div>
        <div className="flex flex-col items-end">
          <p
            role="timer"
            className="text-[1.75rem] leading-[1.1] font-semibold text-honey tabular-nums sm:text-[2.125rem]"
          >
            {formatTimeLeft(left)}
          </p>
          <p className="text-label text-sage">{t('checkout.card.timerUnit')}</p>
        </div>
      </div>
      <div aria-hidden="true" className="h-1.5 overflow-hidden rounded-full bg-paper/20">
        <div className="h-full rounded-full bg-honey" style={{ width: `${percent}%` }} />
      </div>
      {/* A timer is not read out while it runs. */}
      <p role="status" className="sr-only">
        {left <= 60 ? t('checkout.card.timerSoon') : ''}
      </p>
    </section>
  );
}
