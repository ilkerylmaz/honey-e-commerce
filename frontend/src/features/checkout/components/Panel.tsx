import { type ReactNode, useEffect, useId, useRef } from 'react';
import { cn } from '@/shared/lib/utils';

type PanelProps = {
  title: string;
  lead?: ReactNode;
  /** Beside the heading. */
  action?: ReactNode;
  /** `cream` is the order summary's. */
  tone?: 'surface' | 'cream';
  /** For a panel that opens because of a click: the focus follows. */
  focusOnMount?: boolean;
  children?: ReactNode;
};

/** A card with a heading (Figma "Kart başlığı"). */
export function Panel({
  title,
  lead,
  action,
  tone = 'surface',
  focusOnMount = false,
  children,
}: PanelProps) {
  const headingId = useId();
  const headingRef = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    if (focusOnMount) {
      headingRef.current?.focus();
    }
  }, [focusOnMount]);

  return (
    <section
      aria-labelledby={headingId}
      className={cn(
        'flex w-full flex-col gap-5 rounded-card border border-line p-5 md:p-6',
        tone === 'cream' ? 'bg-cream' : 'bg-surface',
      )}
    >
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 flex-col gap-1">
          <h2
            id={headingId}
            ref={headingRef}
            tabIndex={-1}
            className="text-[2.125rem] leading-[1.06] tracking-[-0.03em] text-ink outline-none"
          >
            {title}
          </h2>
          {lead && <p className="text-control text-muted-foreground">{lead}</p>}
        </div>
        {action}
      </div>
      {children}
    </section>
  );
}
