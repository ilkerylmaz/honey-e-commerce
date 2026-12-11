import { ArrowLeft } from 'lucide-react';
import type { ComponentProps, ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { cn } from '@/shared/lib/utils';

type AdminPageProps = {
  title: string;
  lead?: ReactNode;
  /** Beside the heading, e.g. "Yeni ürün". */
  action?: ReactNode;
  back?: { to: string; label: string };
  children?: ReactNode;
};

/** A catalog admin page: document title, heading with lead text and an optional action. */
export function AdminPage({ title, lead, action, back, children }: AdminPageProps) {
  const { t } = useTranslation();

  return (
    <div className="flex flex-col gap-6">
      <title>{`${title} · ${t('nav.admin')} · ${t('app.name')}`}</title>
      <div className="flex flex-col gap-3">
        {back && (
          <Link
            className="inline-flex items-center gap-1.5 self-start text-sm font-semibold text-link hover:text-focus"
            to={back.to}
          >
            <ArrowLeft aria-hidden="true" className="size-4" />
            {back.label}
          </Link>
        )}
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="flex min-w-0 flex-col gap-1">
            <p className="eyebrow" lang="tr">
              {t('adminCatalog.eyebrow')}
            </p>
            <h1 className="text-[2.25rem] leading-[1.1] tracking-[-0.015em] break-words text-ink md:text-section">
              {title}
            </h1>
            {lead && <p className="max-w-2xl text-body text-muted-foreground">{lead}</p>}
          </div>
          {action}
        </div>
      </div>
      {children}
    </div>
  );
}

/** The white card the page content sits in (the "Hesabım" card). */
export function Panel({ className, children, ...props }: ComponentProps<'section'>) {
  return (
    <section
      className={cn(
        'flex flex-col gap-5 rounded-card border border-line bg-surface p-5 md:p-6',
        className,
      )}
      {...props}
    >
      {children}
    </section>
  );
}

/** A smaller heading inside a panel. */
export function PanelTitle({ id, children }: { id?: string; children: ReactNode }) {
  return (
    <h2 id={id} className="font-sans text-lg font-semibold text-ink">
      {children}
    </h2>
  );
}
