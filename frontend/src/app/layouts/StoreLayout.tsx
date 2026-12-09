import { Outlet, ScrollRestoration } from 'react-router';
import { EmailVerificationBanner } from '@/features/auth/EmailVerificationBanner';
import { SiteFooter } from './SiteFooter';
import { SiteHeader } from './SiteHeader';
import { SignOutNotice } from './SignOutNotice';

export function StoreLayout() {
  return (
    <div className="flex min-h-svh flex-col">
      <SiteHeader />
      <SignOutNotice />
      <EmailVerificationBanner />
      <main id="content" className="mx-auto w-full max-w-[1440px] flex-1 px-4 py-8 md:px-16">
        <Outlet />
      </main>
      <SiteFooter />
      <ScrollRestoration />
    </div>
  );
}
