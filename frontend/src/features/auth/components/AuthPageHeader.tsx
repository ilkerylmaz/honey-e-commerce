import { type ReactNode, useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';

type AuthPageHeaderProps = {
  eyebrow: string;
  title: string;
  lead?: ReactNode;
  /** Moves focus to the heading on mount: for a state that replaces a form in place. */
  focusOnMount?: boolean;
};

/** Step label ("01 / HESAP"), page heading and lead text of an auth screen. */
export function AuthPageHeader({
  eyebrow,
  title,
  lead,
  focusOnMount = false,
}: AuthPageHeaderProps) {
  const { t } = useTranslation();
  const headingRef = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    if (focusOnMount) {
      headingRef.current?.focus();
    }
  }, [focusOnMount]);

  return (
    <div className="flex flex-col gap-3">
      <title>{`${title} · ${t('app.name')}`}</title>
      <p className="eyebrow">{eyebrow}</p>
      <h1
        ref={headingRef}
        tabIndex={-1}
        className="text-section text-ink outline-none lg:text-page"
      >
        {title}
      </h1>
      {lead && <p className="text-body text-muted-foreground">{lead}</p>}
    </div>
  );
}
