import { type ReactNode, useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { cn } from '@/shared/lib/utils';
import { PAGE_HEADING } from '@/shared/ui/page-focus';

type AccountSectionProps = {
  title: string;
  lead?: ReactNode;
  /** Beside the heading, e.g. "Adres ekle". */
  action?: ReactNode;
  /**
   * Moves focus to the heading on mount: for a screen that replaces another in the same card,
   * such as the address form or a delete confirmation.
   */
  focusOnMount?: boolean;
  className?: string;
  children?: ReactNode;
};

/** The white card on the right of the account menu: heading, lead text and content. */
export function AccountSection({
  title,
  lead,
  action,
  focusOnMount = false,
  className,
  children,
}: AccountSectionProps) {
  const { t } = useTranslation();
  const headingRef = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    if (focusOnMount) {
      headingRef.current?.focus();
    }
  }, [focusOnMount]);

  return (
    <section
      aria-labelledby="account-section-title"
      className={cn(
        'flex flex-col gap-6 rounded-card border border-line bg-surface p-5 md:p-6',
        className,
      )}
    >
      <title>{`${title} · ${t('pages.account.title')} · ${t('app.name')}`}</title>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="flex min-w-0 flex-col gap-1">
          <h2
            id="account-section-title"
            ref={headingRef}
            tabIndex={-1}
            {...PAGE_HEADING}
            className="text-[2.25rem] leading-[1.1] tracking-[-0.015em] break-words text-ink outline-none md:text-section"
          >
            {title}
          </h2>
          {lead && <p className="text-body text-muted-foreground">{lead}</p>}
        </div>
        {action}
      </div>
      {children}
    </section>
  );
}
