import { FolderTree, LayoutDashboard, Package } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink, Outlet } from 'react-router';
import { useCurrentUser } from '@/shared/auth/use-current-user';

export function AdminLayout() {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  // The catalog pages answer "no access" without this permission; do not offer them.
  const canEditCatalog = profile?.permissions.includes('catalog:write') ?? false;

  const items = [
    { to: '/admin', end: true, icon: LayoutDashboard, label: t('pages.admin.title') },
    ...(canEditCatalog
      ? [
          {
            to: '/admin/urunler',
            end: false,
            icon: Package,
            label: t('adminCatalog.nav.products'),
          },
          {
            to: '/admin/kategoriler',
            end: false,
            icon: FolderTree,
            label: t('adminCatalog.nav.categories'),
          },
        ]
      : []),
  ];

  return (
    <>
      <header className="border-b border-line bg-surface">
        <a className="sr-only focus:not-sr-only focus:block focus:p-2" href="#content">
          {t('common.skipToContent')}
        </a>
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-x-6 gap-y-3 px-4 py-3 md:px-6">
          <Link className="font-heading text-xl text-ink" to="/admin">
            {t('nav.admin')}
          </Link>
          <nav
            aria-label={t('nav.adminMenu')}
            className="order-last w-full md:order-none md:w-auto"
          >
            <ul className="flex flex-wrap gap-1">
              {items.map(({ to, end, icon: Icon, label }) => (
                <li key={to}>
                  <NavLink
                    end={end}
                    to={to}
                    className="group flex min-h-11 items-center gap-2 rounded-control px-3.5 text-control font-semibold text-ink hover:bg-cream/60 aria-[current=page]:bg-cream"
                  >
                    <Icon aria-hidden="true" className="size-4 shrink-0" />
                    <span className="group-aria-[current=page]:text-link group-aria-[current=page]:underline group-aria-[current=page]:underline-offset-4">
                      {label}
                    </span>
                  </NavLink>
                </li>
              ))}
            </ul>
          </nav>
          <Link className="text-sm font-semibold text-link hover:text-focus" to="/">
            {t('nav.store')}
          </Link>
        </div>
      </header>
      <main id="content" className="mx-auto max-w-6xl px-4 py-8 md:px-6">
        <Outlet />
      </main>
    </>
  );
}
