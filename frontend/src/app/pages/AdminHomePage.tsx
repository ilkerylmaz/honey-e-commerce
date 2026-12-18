import { Navigate } from 'react-router';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { ADMIN_ORDERS_PATH } from '@/shared/order/paths';
import { PlaceholderPage } from './PlaceholderPage';

/** `/admin`: the orders, until the dashboard is there (spec F5 §12, 5.3). */
export function AdminHomePage() {
  const { profile } = useCurrentUser();
  return profile?.permissions.includes('order:manage') ? (
    <Navigate to={ADMIN_ORDERS_PATH} replace />
  ) : (
    <PlaceholderPage titleKey="pages.admin.title" />
  );
}
