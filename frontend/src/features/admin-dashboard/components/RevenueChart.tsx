import { type KeyboardEvent, useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { DailyRevenueResponse } from '@/shared/api/generated/model';
import { formatDate, formatShortDate } from '@/shared/lib/date';
import { formatPrice, formatPriceShort } from '@/shared/lib/money';
import { cn } from '@/shared/lib/utils';
import { axisTicks } from '../lib/scale';

/** Height of the plot in pixels; its width follows the page. */
const HEIGHT = 200;
/** Part of a day's width that its bar takes. */
const BAR = 0.64;

/**
 * Revenue per day as bars. A day shows its figures under the pointer or, with the keyboard, like
 * the value of a slider: one tab stop, and the arrow keys go from day to day. The same figures are
 * in a table below.
 */
export function RevenueChart({ days }: { days: DailyRevenueResponse[] }) {
  const { t } = useTranslation();
  const [active, setActive] = useState<number | null>(null);

  const last = days.length - 1;
  const ticks = axisTicks(Math.max(...days.map((day) => Number(day.revenue))));
  const top = ticks.at(-1) || 1;
  const left = (index: number) => ((index + 0.5) / days.length) * 100;
  const figures = (day: DailyRevenueResponse) =>
    `${formatPrice(day.revenue)} · ${t('adminDashboard.orders', { count: day.orderCount })}`;

  const current = active ?? last;
  const shown = active === null ? undefined : days[active];

  const onKeyDown = (event: KeyboardEvent) => {
    const steps: Record<string, number> = {
      ArrowLeft: current - 1,
      ArrowDown: current - 1,
      ArrowRight: current + 1,
      ArrowUp: current + 1,
      PageDown: current - 7,
      PageUp: current + 7,
      Home: 0,
      End: last,
    };
    const next = steps[event.key];
    if (event.key === 'Escape') {
      setActive(null);
    } else if (next !== undefined) {
      event.preventDefault();
      setActive(Math.min(last, Math.max(0, next)));
    }
  };

  return (
    <div className="flex flex-col gap-4">
      <div className="flex pt-12 pb-7">
        <div aria-hidden="true" className="relative w-14 shrink-0" style={{ height: HEIGHT }}>
          {ticks.map((tick) => (
            <span
              key={tick}
              className="absolute right-2 translate-y-1/2 text-label whitespace-nowrap text-muted-foreground tabular-nums"
              style={{ bottom: `${(tick / top) * 100}%` }}
            >
              {formatPriceShort(tick)}
            </span>
          ))}
        </div>
        <div
          role="slider"
          tabIndex={0}
          aria-label={t('adminDashboard.revenue.day')}
          aria-valuemin={1}
          aria-valuemax={days.length}
          aria-valuenow={current + 1}
          aria-valuetext={`${formatDate(days[current]!.day)}: ${figures(days[current]!)}`}
          className="relative min-w-0 flex-1 rounded-[4px] outline-offset-4 focus-visible:outline-2 focus-visible:outline-focus"
          style={{ height: HEIGHT }}
          onKeyDown={onKeyDown}
          onFocus={() => setActive((day) => day ?? last)}
          onBlur={() => setActive(null)}
          onPointerLeave={(event) => {
            // A finger leaves as soon as it is lifted, but the figures are still to be read.
            if (event.pointerType !== 'touch') {
              setActive(null);
            }
          }}
        >
          <svg aria-hidden="true" width="100%" height={HEIGHT} className="block">
            {ticks.map((tick) => {
              const y = HEIGHT - (tick / top) * HEIGHT;
              return (
                <line
                  key={tick}
                  x1="0"
                  x2="100%"
                  y1={Math.min(HEIGHT - 0.5, Math.max(0.5, y))}
                  y2={Math.min(HEIGHT - 0.5, Math.max(0.5, y))}
                  className={tick === 0 ? 'stroke-(--kovan-control)' : 'stroke-line'}
                />
              );
            })}
            {days.map((day, index) => {
              const width = 100 / days.length;
              const height = (Number(day.revenue) / top) * HEIGHT;
              return (
                <g key={day.day} onPointerEnter={() => setActive(index)}>
                  {/* The whole column reacts, not only the bar. */}
                  <rect
                    x={`${index * width}%`}
                    width={`${width}%`}
                    height={HEIGHT}
                    className={index === active ? 'fill-honey/30' : 'fill-transparent'}
                  />
                  {height > 0 && (
                    // Its lower end is cut off by the drawing, so that only the upper one is round.
                    <rect
                      x={`${(index + (1 - BAR) / 2) * width}%`}
                      y={HEIGHT - Math.max(2, height)}
                      width={`${width * BAR}%`}
                      height={Math.max(2, height) + 4}
                      rx="3"
                      className="fill-link"
                    />
                  )}
                </g>
              );
            })}
          </svg>
          {days.map(
            (day, index) =>
              (last - index) % 7 === 0 && (
                <span
                  key={day.day}
                  aria-hidden="true"
                  className={cn(
                    'absolute top-full -translate-x-1/2 pt-2 text-label whitespace-nowrap text-muted-foreground',
                    // The outermost label would leave the card on a phone.
                    index === last && 'max-sm:-translate-x-3/4',
                  )}
                  style={{ left: `${left(index)}%` }}
                >
                  {formatShortDate(day.day)}
                </span>
              ),
          )}
          {shown && (
            <div
              data-testid="chart-readout"
              aria-hidden="true"
              className="pointer-events-none absolute bottom-full mb-1 rounded-control border border-line bg-surface px-3 py-1.5 text-sm whitespace-nowrap shadow-sm"
              // At the edges it moves inwards instead of leaving the card.
              style={{
                left: `${left(active!)}%`,
                transform: `translateX(-${left(active!)}%)`,
              }}
            >
              <span className="font-semibold text-ink">{figures(shown)}</span>{' '}
              <span className="text-muted-foreground">{formatShortDate(shown.day)}</span>
            </div>
          )}
        </div>
      </div>

      <details className="text-sm">
        <summary className="link-text w-fit cursor-pointer">
          {t('adminDashboard.revenue.asTable')}
        </summary>
        <table className="mt-3 w-full max-w-md tabular-nums">
          <caption className="sr-only">{t('adminDashboard.revenue.title')}</caption>
          <thead className="text-muted-foreground">
            <tr>
              <th scope="col" className="py-1.5 text-left font-semibold">
                {t('adminDashboard.revenue.day')}
              </th>
              <th scope="col" className="py-1.5 text-right font-semibold">
                {t('adminDashboard.revenue.orders')}
              </th>
              <th scope="col" className="py-1.5 text-right font-semibold">
                {t('adminDashboard.revenue.amount')}
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-line text-ink">
            {days.toReversed().map((day) => (
              <tr key={day.day}>
                <th scope="row" className="py-1.5 text-left font-normal">
                  {formatDate(day.day)}
                </th>
                <td className="py-1.5 text-right">{day.orderCount}</td>
                <td className="py-1.5 text-right">{formatPrice(day.revenue)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </div>
  );
}
