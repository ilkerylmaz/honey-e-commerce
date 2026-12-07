import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink } from 'react-router';

type SiteHeaderProps = {
  title: string;
  navLabel: string;
  links: ReadonlyArray<{ to: string; label: string }>;
  children?: ReactNode;
};

export function SiteHeader({ title, navLabel, links, children }: SiteHeaderProps) {
  const { t } = useTranslation();

  return (
    <header className="border-b">
      <a className="sr-only focus:not-sr-only focus:block focus:p-2" href="#content">
        {t('common.skipToContent')}
      </a>
      <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-4 p-4">
        <Link className="font-semibold" to="/">
          {title}
        </Link>
        <nav aria-label={navLabel}>
          <ul className="flex flex-wrap gap-4">
            {links.map((link) => (
              <li key={link.to}>
                <NavLink
                  className="text-muted-foreground aria-[current=page]:text-foreground"
                  end
                  to={link.to}
                >
                  {link.label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        {children}
      </div>
    </header>
  );
}
