import { Heart, LockKeyhole, MapPin, Package, UserRound } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink, Outlet, useNavigate } from 'react-router';
import { signOut } from '@/shared/auth/session';
import { useCurrentUser } from '@/shared/auth/use-current-user';

/**
 * Nested inside StoreLayout (Figma "Hesabım" frames): breadcrumb, page heading, the account menu
 * on the left and the current section on the right.
 */
export function AccountLayout() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { profile } = useCurrentUser();
  const fullName = [profile?.firstName, profile?.lastName].filter(Boolean).join(' ');
  const email = profile?.email ?? '';
  const at = email.indexOf('@');
  const [emailLocal, emailDomain] = at < 0 ? [email, ''] : [email.slice(0, at), email.slice(at)];

  const items = [
    { to: '/hesabim', end: true, icon: UserRound, label: t('account.menu.profile') },
    { to: '/hesabim/adresler', end: false, icon: MapPin, label: t('account.menu.addresses') },
    { to: '/hesabim/guvenlik', end: true, icon: LockKeyhole, label: t('account.menu.security') },
    { to: '/hesabim/favoriler', end: true, icon: Heart, label: t('account.menu.favorites') },
    { to: '/hesabim/siparisler', end: false, icon: Package, label: t('account.menu.orders') },
  ];

  return (
    <div className="flex flex-col gap-8">
      <div className="flex flex-col gap-4">
        <nav aria-label={t('nav.breadcrumb')}>
          <ol className="flex flex-wrap items-center gap-3 text-sm text-muted-foreground">
            <li>
              <Link className="link-text" to="/">
                {t('nav.home')}
              </Link>
            </li>
            <li aria-hidden="true">/</li>
            <li aria-current="page">{t('pages.account.title')}</li>
          </ol>
        </nav>
        <p className="eyebrow" lang="tr">
          {t('account.eyebrow')}
        </p>
        <h1 className="text-section text-ink lg:text-page">{t('pages.account.title')}</h1>
      </div>
      <div className="grid items-start gap-6 md:grid-cols-[17.75rem_1fr]">
        <nav
          aria-label={t('nav.accountMenu')}
          className="flex flex-col gap-2 rounded-card border border-line bg-surface p-4"
        >
          {profile && (
            <div className="mb-1 flex flex-col gap-1 rounded-[16px] bg-cream px-3.5 py-3">
              {fullName && <p className="font-semibold break-words text-ink">{fullName}</p>}
              <p className="text-sm break-words text-muted-foreground">
                {/* A long address may wrap before the @ rather than mid-word. */}
                {emailLocal}
                <wbr />
                {emailDomain}
              </p>
            </div>
          )}
          <ul className="flex flex-col gap-1">
            {items.map(({ to, end, icon: Icon, label }) => (
              <li key={to}>
                <NavLink
                  end={end}
                  to={to}
                  className="group flex min-h-11 items-center gap-3 rounded-control px-3.5 font-semibold text-ink hover:bg-cream/60 aria-[current=page]:bg-cream"
                >
                  <Icon aria-hidden="true" className="size-4 shrink-0" />
                  <span className="group-aria-[current=page]:text-link group-aria-[current=page]:underline group-aria-[current=page]:underline-offset-4">
                    {label}
                  </span>
                </NavLink>
              </li>
            ))}
            <li>
              <button
                type="button"
                className="flex min-h-11 w-full items-center px-3.5 text-left text-sm font-semibold text-link hover:text-focus"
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
        <div className="min-w-0">
          <Outlet />
        </div>
      </div>
    </div>
  );
}
