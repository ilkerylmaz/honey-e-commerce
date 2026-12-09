import { ShoppingBag, UserRound } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink, useNavigate } from 'react-router';
import { useAuthStore } from '@/shared/auth/auth-store';
import { signOut } from '@/shared/auth/session';
import { BrandLogo } from '@/shared/ui/brand-logo';

/** Store header (Figma "Hesabım" frame): announcement bar, logo, main menu, account and cart. */
export function SiteHeader() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const status = useAuthStore((state) => state.status);
  const signedIn = status === 'authenticated';

  const links = [
    { to: '/', label: t('nav.home') },
    { to: '/ballar', label: t('nav.honeys') },
    { to: '/ari-urunleri', label: t('nav.beeProducts') },
  ];

  return (
    <header>
      <a
        className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-10 focus:rounded-control focus:bg-surface focus:p-2"
        href="#content"
      >
        {t('common.skipToContent')}
      </a>
      <p className="bg-forest px-4 py-2 text-center text-sm font-semibold text-paper">
        {t('layout.announcement')}
      </p>
      <div className="mx-auto flex max-w-[1440px] flex-wrap items-center justify-between gap-x-8 gap-y-3 px-4 py-4 md:px-16">
        <Link to="/" aria-label={t('app.homeLink')} className="text-ink">
          <BrandLogo />
        </Link>
        <nav aria-label={t('nav.main')} className="order-last w-full md:order-none md:w-auto">
          <ul className="flex flex-wrap gap-x-8 gap-y-2">
            {links.map((link) => (
              <li key={link.to}>
                <NavLink
                  className="inline-flex min-h-10 items-center text-sm font-semibold text-ink hover:text-link aria-[current=page]:text-link"
                  end
                  to={link.to}
                >
                  {link.label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        <div className="flex items-center gap-5">
          <Link
            to={signedIn ? '/hesabim' : '/giris'}
            className="inline-flex min-h-10 items-center gap-2 text-sm"
          >
            <UserRound aria-hidden="true" className="size-4 text-ink" />
            <span className="link-text">{signedIn ? t('nav.account') : t('nav.login')}</span>
          </Link>
          {signedIn && (
            <button
              type="button"
              className="inline-flex min-h-10 items-center text-sm font-semibold text-link hover:text-focus"
              onClick={() => {
                // A failure is shown by SignOutNotice; the local session has ended either way.
                void signOut()
                  .catch(() => {})
                  .finally(() => void navigate('/'));
              }}
            >
              {t('nav.logout')}
            </button>
          )}
          {/* The cart arrives in Faz 3; until then it is always empty. */}
          <Link
            to="/sepet"
            className="inline-flex min-h-10 items-center gap-2 rounded-control bg-honey px-4 text-sm font-semibold text-ink hover:brightness-95"
          >
            <ShoppingBag aria-hidden="true" className="size-4" />
            {t('nav.cart', { count: 0 })}
          </Link>
        </div>
      </div>
    </header>
  );
}
