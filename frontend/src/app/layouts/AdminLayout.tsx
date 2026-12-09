import { useTranslation } from 'react-i18next';
import { Link, NavLink, Outlet } from 'react-router';

export function AdminLayout() {
  const { t } = useTranslation();

  return (
    <>
      <header className="border-b border-line">
        <a className="sr-only focus:not-sr-only focus:block focus:p-2" href="#content">
          {t('common.skipToContent')}
        </a>
        <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-4 p-4">
          <Link className="font-semibold" to="/admin">
            {t('nav.admin')}
          </Link>
          <nav aria-label={t('nav.adminMenu')}>
            <ul className="flex flex-wrap gap-4">
              <li>
                <NavLink
                  className="text-muted-foreground aria-[current=page]:text-foreground"
                  end
                  to="/admin"
                >
                  {t('pages.admin.title')}
                </NavLink>
              </li>
            </ul>
          </nav>
          <Link className="text-muted-foreground" to="/">
            {t('nav.store')}
          </Link>
        </div>
      </header>
      <main id="content" className="mx-auto max-w-5xl p-6">
        <Outlet />
      </main>
    </>
  );
}
