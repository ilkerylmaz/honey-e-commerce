import { Outlet, ScrollRestoration } from 'react-router';
import { EmailVerificationBanner } from '@/features/auth/EmailVerificationBanner';
import { CartDrawer } from '@/features/cart/components/CartDrawer';
import { PageContent } from '@/shared/ui/page-content';
import { SiteFooter } from './SiteFooter';
import { SiteHeader } from './SiteHeader';
import { RouteNotice } from './RouteNotice';
import { SignOutNotice } from './SignOutNotice';

export function StoreLayout() {
  return (
    <div className="flex min-h-svh flex-col">
      <SiteHeader />
      <SignOutNotice />
      <RouteNotice />
      <EmailVerificationBanner />
      <PageContent className="mx-auto w-full max-w-[1440px] flex-1 px-4 py-8 md:px-8 lg:px-16">
        <Outlet />
      </PageContent>
      <SiteFooter />
      <CartDrawer />
      <ScrollRestoration />
    </div>
  );
}
