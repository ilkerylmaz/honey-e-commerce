import { ArrowUpRight, LogOut, Menu, ShoppingBag, UserRound, X } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink, useNavigate } from 'react-router';
import { SearchBox } from '@/features/catalog/components/SearchBox';
import { useCategoryLinks } from '@/features/catalog/use-category-links';
import { useAuthStore } from '@/shared/auth/auth-store';
import { signOut } from '@/shared/auth/session';
import { useCartUiStore } from '@/shared/cart/cart-ui-store';
import { useCart } from '@/shared/cart/use-cart';
import { useFreeShipping } from '@/shared/shipping/use-free-shipping';
import { BrandLogo } from '@/shared/ui/brand-logo';
import { Button } from '@/shared/ui/button';
import { Sheet, SheetClose, SheetContent, SheetTitle, SheetTrigger } from '@/shared/ui/sheet';

type MenuLink = { to: string; label: string };

/**
 * Store header (Figma "Üst menü"): announcement bar, logo, main menu with the categories, search,
 * account and cart. Narrow screens get the menu in a sheet (Figma "Mobil menü").
 */
export function SiteHeader() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const status = useAuthStore((state) => state.status);
  const signedIn = status === 'authenticated';

  const links: MenuLink[] = [{ to: '/', label: t('nav.home') }, ...useCategoryLinks()];
  const accountLink: MenuLink = signedIn
    ? { to: '/hesabim', label: t('nav.account') }
    : { to: '/giris', label: t('nav.login') };
  const { itemCount } = useCart();
  const openCart = useCartUiStore((state) => state.openDrawer);
  const freeShipping = useFreeShipping();
  const cartLabel = t('nav.cart', { count: itemCount });

  const logout = () => {
    // A failure is shown by SignOutNotice; the local session has ended either way.
    void signOut()
      .catch(() => {})
      .finally(() => void navigate('/'));
  };

  return (
    <header>
      <a
        className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-10 focus:rounded-control focus:bg-surface focus:p-2"
        href="#content"
      >
        {t('common.skipToContent')}
      </a>
      {/* Empty while it loads, so that the page does not jump. */}
      {(freeShipping.isPending || freeShipping.orders) && (
        <p className="min-h-9 bg-forest px-4 py-2 text-center text-sm font-semibold text-paper">
          {freeShipping.orders && t('layout.announcement', { orders: freeShipping.orders })}
        </p>
      )}
      <div className="mx-auto flex max-w-[1440px] flex-wrap items-center justify-between gap-x-6 gap-y-3 px-4 py-4 md:px-8 lg:px-16 xl:flex-nowrap">
        <Link to="/" aria-label={t('app.homeLink')} className="shrink-0 text-ink">
          <BrandLogo />
        </Link>
        <nav aria-label={t('nav.main')} className="hidden lg:block">
          <ul className="flex flex-wrap gap-x-5 gap-y-2 xl:gap-x-6">
            {links.map((link) => (
              <li key={link.to}>
                <NavLink
                  className="inline-flex min-h-10 items-center text-sm font-semibold text-ink hover:text-link aria-[current=page]:text-link aria-[current=page]:underline aria-[current=page]:underline-offset-4"
                  end
                  to={link.to}
                >
                  {link.label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        {/*
         * Its own row below the logo until the screen is wide enough to fit it beside the menu. There it only
         * gets what the menu leaves: the admin decides how many categories there are.
         */}
        <SearchBox className="order-last w-full xl:order-none xl:w-44 xl:max-w-64 xl:grow" />
        <div className="flex shrink-0 items-center gap-3 sm:gap-5">
          <Link to={accountLink.to} className="inline-flex min-h-11 items-center gap-2 text-sm">
            <UserRound aria-hidden="true" className="size-5 text-ink sm:size-4" />
            <span className="link-text max-sm:sr-only">{accountLink.label}</span>
          </Link>
          {signedIn && (
            <button
              type="button"
              className="inline-flex min-h-10 items-center text-sm font-semibold text-link hover:text-focus max-lg:hidden"
              onClick={logout}
            >
              {t('nav.logout')}
            </button>
          )}
          <button
            type="button"
            aria-haspopup="dialog"
            onClick={openCart}
            className="inline-flex min-h-11 items-center gap-2 rounded-control bg-honey px-4 text-sm font-semibold text-ink hover:brightness-95"
          >
            <ShoppingBag aria-hidden="true" className="size-4" />
            {cartLabel}
          </button>
          <MobileMenu
            links={[...links, accountLink, { to: '/sepet', label: cartLabel }]}
            onLogout={signedIn ? logout : undefined}
          />
        </div>
      </div>
    </header>
  );
}

type MobileMenuProps = {
  links: MenuLink[];
  /** Offered when signed in: the header hides its own button on narrow screens. */
  onLogout?: () => void;
};

/** The store menu in a sheet, for screens too narrow for the main menu (Figma "Mobil menü"). */
function MobileMenu({ links, onLogout }: MobileMenuProps) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const itemClass =
    'flex min-h-14 w-full items-center justify-between rounded-[16px] border border-line bg-surface px-4 text-body font-semibold text-ink hover:border-control';

  return (
    <Sheet open={open} onOpenChange={setOpen}>
      <SheetTrigger asChild>
        <Button
          variant="secondary"
          size="icon"
          className="size-11 lg:hidden"
          aria-label={t('nav.openMenu')}
        >
          <Menu aria-hidden="true" className="size-5" />
        </Button>
      </SheetTrigger>
      <SheetContent
        side="right"
        showCloseButton={false}
        aria-describedby={undefined}
        className="w-full gap-6 overflow-y-auto bg-paper p-4 sm:max-w-sm"
      >
        <div className="flex items-center justify-between gap-4">
          <SheetTitle className="font-heading text-section font-normal text-ink">
            {t('nav.menuTitle')}
          </SheetTitle>
          <SheetClose asChild>
            <Button
              variant="secondary"
              size="icon"
              className="size-11"
              aria-label={t('nav.closeMenu')}
            >
              <X aria-hidden="true" className="size-5" />
            </Button>
          </SheetClose>
        </div>
        <nav aria-label={t('nav.mobileMenu')}>
          <ul className="flex flex-col gap-3">
            {links.map((link) => (
              <li key={link.to}>
                <Link to={link.to} onClick={() => setOpen(false)} className={itemClass}>
                  {link.label}
                  <ArrowUpRight aria-hidden="true" className="size-4 text-link" />
                </Link>
              </li>
            ))}
            {onLogout && (
              <li>
                <button
                  type="button"
                  className={itemClass}
                  onClick={() => {
                    setOpen(false);
                    onLogout();
                  }}
                >
                  {t('nav.logout')}
                  <LogOut aria-hidden="true" className="size-4 text-link" />
                </button>
              </li>
            )}
          </ul>
        </nav>
      </SheetContent>
    </Sheet>
  );
}
