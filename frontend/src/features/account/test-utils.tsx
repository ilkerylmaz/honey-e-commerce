import { useLocation } from 'react-router';
import { useAuthStore } from '@/shared/auth/auth-store';
import { renderRoutes } from '@/test/render';
import { accountRoutes } from './routes';

/** Stands in for pages outside this feature and shows the navigation state they received. */
function Elsewhere({ name }: { name: string }) {
  const state: unknown = useLocation().state;
  return (
    <>
      <h1>{name}</h1>
      <p data-testid="location-state">{JSON.stringify(state ?? null)}</p>
    </>
  );
}

/** Renders the account pages for a signed-in user, without the app's layouts and guards. */
export function renderAccount(path: string) {
  useAuthStore.setState({ accessToken: 'access-token', status: 'authenticated' });
  return renderRoutes(
    [
      { path: '/hesabim', children: accountRoutes },
      { path: '/giris', element: <Elsewhere name="login page" /> },
      { path: '*', element: <Elsewhere name="other page" /> },
    ],
    path,
  );
}
