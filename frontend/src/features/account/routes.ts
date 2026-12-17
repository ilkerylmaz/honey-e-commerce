import type { RouteObject } from 'react-router';

/** The pages under /hesabim, each loaded on demand. src/app nests them in the account layout. */
export const accountRoutes: RouteObject[] = [
  {
    index: true,
    lazy: async () => ({ Component: (await import('./pages/ProfilePage')).ProfilePage }),
  },
  {
    path: 'adresler',
    lazy: async () => ({ Component: (await import('./pages/AddressesPage')).AddressesPage }),
  },
  {
    path: 'adresler/yeni',
    lazy: async () => ({ Component: (await import('./pages/AddressFormPage')).AddressFormPage }),
  },
  {
    path: 'adresler/:addressId/duzenle',
    lazy: async () => ({ Component: (await import('./pages/AddressFormPage')).AddressFormPage }),
  },
  {
    path: 'adresler/:addressId/sil',
    lazy: async () => ({
      Component: (await import('./pages/AddressDeletePage')).AddressDeletePage,
    }),
  },
  {
    path: 'guvenlik',
    lazy: async () => ({ Component: (await import('./pages/SecurityPage')).SecurityPage }),
  },
  {
    path: 'favoriler',
    lazy: async () => ({ Component: (await import('./pages/FavoritesPage')).FavoritesPage }),
  },
  {
    path: 'siparisler',
    lazy: async () => ({ Component: (await import('./pages/OrdersPage')).OrdersPage }),
  },
  {
    path: 'siparisler/:no',
    lazy: async () => ({
      Component: (await import('./pages/OrderDetailPage')).OrderDetailPage,
    }),
  },
];
