import { useTranslation } from 'react-i18next';
import { NavLink, Outlet } from 'react-router';

/** Nested inside StoreLayout: account pages keep the shop header and add their own menu. */
export function AccountLayout() {
  const { t } = useTranslation();

  return (
    <div className="grid gap-6 md:grid-cols-[12rem_1fr]">
      <nav aria-label={t('nav.accountMenu')}>
        <NavLink end to="/hesabim">
          {t('nav.account')}
        </NavLink>
      </nav>
      <div>
        <Outlet />
      </div>
    </div>
  );
}
