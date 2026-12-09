import { useTranslation } from 'react-i18next';
import { NavLink, Outlet, useNavigate } from 'react-router';
import { signOut } from '@/shared/auth/session';

/** Nested inside StoreLayout: account pages keep the shop header and add their own menu. */
export function AccountLayout() {
  const { t } = useTranslation();
  const navigate = useNavigate();

  return (
    <div className="grid gap-6 md:grid-cols-[17.75rem_1fr]">
      <nav aria-label={t('nav.accountMenu')}>
        <ul className="flex flex-col gap-1 rounded-card border border-line bg-surface p-4">
          <li>
            <NavLink
              end
              to="/hesabim"
              className="flex min-h-11 items-center rounded-control px-3 font-semibold text-ink aria-[current=page]:bg-cream aria-[current=page]:text-link aria-[current=page]:underline"
            >
              {t('nav.account')}
            </NavLink>
          </li>
          <li>
            <button
              type="button"
              className="flex min-h-11 w-full items-center px-3 text-left text-sm font-semibold text-link hover:text-focus"
              onClick={() => {
                // A failure is shown by SignOutNotice; the local session has ended either way.
                void signOut()
                  .catch(() => {})
                  .finally(() => void navigate('/'));
              }}
            >
              {t('nav.logout')}
            </button>
          </li>
        </ul>
      </nav>
      <div>
        <Outlet />
      </div>
    </div>
  );
}
