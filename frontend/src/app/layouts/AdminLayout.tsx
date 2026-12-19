import {
  FolderTree,
  History,
  LayoutDashboard,
  type LucideIcon,
  Menu,
  Package,
  ReceiptText,
  Settings,
  Store,
  Users,
  X,
} from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink, Outlet } from 'react-router';
// Adds the admin texts to t() before any page below this layout renders.
import '@/i18n/admin';
import {
  ADMIN_AUDIT_PATH,
  ADMIN_PRODUCTS_PATH,
  ADMIN_SETTINGS_PATH,
  ADMIN_USERS_PATH,
} from '@/shared/admin/paths';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { ADMIN_ORDERS_PATH } from '@/shared/order/paths';
import { Button } from '@/shared/ui/button';
import { PageContent } from '@/shared/ui/page-content';
import { Sheet, SheetClose, SheetContent, SheetTitle, SheetTrigger } from '@/shared/ui/sheet';

type MenuItem = { to: string; end?: boolean; icon: LucideIcon; label: string };

/** The menu on the left, or in a drawer on narrow screens, and the page beside it (spec F5 §9). */
export function AdminLayout() {
  const { t } = useTranslation();
  const items = useMenu();

  return (
    <div className="lg:grid lg:grid-cols-[15rem_minmax(0,1fr)]">
      <a className="sr-only focus:not-sr-only focus:block focus:p-2 lg:col-span-2" href="#content">
        {t('common.skipToContent')}
      </a>
      <header className="flex items-center justify-between gap-4 border-b border-line bg-surface px-4 py-3 md:px-6 lg:hidden">
        <HomeLink />
        <MobileMenu items={items} />
      </header>
      <aside className="sticky top-0 hidden h-dvh flex-col gap-6 overflow-y-auto border-r border-line bg-surface p-4 lg:flex">
        <HomeLink />
        <MenuList items={items} />
      </aside>
      <PageContent className="mx-auto w-full max-w-6xl min-w-0 px-4 py-8 md:px-6">
        <Outlet />
      </PageContent>
    </div>
  );
}

/** Only the pages this admin may open; the others would answer "no access". */
function useMenu(): MenuItem[] {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  const may = (permission: string) => profile?.permissions.includes(permission) ?? false;

  return [
    { to: '/admin', end: true, icon: LayoutDashboard, label: t('adminDashboard.nav') },
    ...(may('order:manage')
      ? [{ to: ADMIN_ORDERS_PATH, icon: ReceiptText, label: t('adminOrders.nav') }]
      : []),
    ...(may('catalog:write')
      ? [
          { to: ADMIN_PRODUCTS_PATH, icon: Package, label: t('adminCatalog.nav.products') },
          { to: '/admin/kategoriler', icon: FolderTree, label: t('adminCatalog.nav.categories') },
        ]
      : []),
    ...(may('user:manage')
      ? [{ to: ADMIN_USERS_PATH, icon: Users, label: t('adminUsers.nav') }]
      : []),
    ...(may('audit:read')
      ? [{ to: ADMIN_AUDIT_PATH, icon: History, label: t('adminAudit.nav') }]
      : []),
    ...(may('settings:write')
      ? [{ to: ADMIN_SETTINGS_PATH, icon: Settings, label: t('adminSettings.nav') }]
      : []),
  ];
}

function HomeLink() {
  const { t } = useTranslation();
  return (
    <Link className="px-3.5 font-heading text-xl text-ink max-lg:px-0" to="/admin">
      {t('nav.admin')}
    </Link>
  );
}

const itemClass =
  'group flex min-h-11 items-center gap-2.5 rounded-control px-3.5 text-control font-semibold text-ink hover:bg-cream/60 aria-[current=page]:bg-cream';

function MenuList({ items, onNavigate }: { items: MenuItem[]; onNavigate?: () => void }) {
  const { t } = useTranslation();
  return (
    <nav aria-label={t('nav.adminMenu')} className="flex flex-1 flex-col justify-between gap-6">
      <ul className="flex flex-col gap-1">
        {items.map(({ to, end, icon: Icon, label }) => (
          <li key={to}>
            <NavLink end={end} to={to} className={itemClass} onClick={onNavigate}>
              <Icon aria-hidden="true" className="size-4 shrink-0" />
              <span className="group-aria-[current=page]:text-link group-aria-[current=page]:underline group-aria-[current=page]:underline-offset-4">
                {label}
              </span>
            </NavLink>
          </li>
        ))}
      </ul>
      <Link className={itemClass} to="/">
        <Store aria-hidden="true" className="size-4 shrink-0" />
        {t('nav.store')}
      </Link>
    </nav>
  );
}

function MobileMenu({ items }: { items: MenuItem[] }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);

  return (
    <Sheet open={open} onOpenChange={setOpen}>
      <SheetTrigger asChild>
        <Button variant="secondary" size="icon" className="size-11" aria-label={t('nav.openMenu')}>
          <Menu aria-hidden="true" />
        </Button>
      </SheetTrigger>
      <SheetContent
        side="left"
        showCloseButton={false}
        aria-describedby={undefined}
        className="w-72 gap-6 overflow-y-auto bg-surface p-4"
      >
        <div className="flex items-center justify-between gap-4">
          <SheetTitle className="font-heading text-xl font-normal text-ink">
            {t('nav.admin')}
          </SheetTitle>
          <SheetClose asChild>
            <Button
              variant="secondary"
              size="icon"
              className="size-11"
              aria-label={t('nav.closeMenu')}
            >
              <X aria-hidden="true" />
            </Button>
          </SheetClose>
        </div>
        <MenuList items={items} onNavigate={() => setOpen(false)} />
      </SheetContent>
    </Sheet>
  );
}
