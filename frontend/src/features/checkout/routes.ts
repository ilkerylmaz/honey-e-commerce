import type { RouteObject } from 'react-router';

/** The checkout, for signed-in customers. src/app nests it in the store layout and the guard. */
export const checkoutRoutes: RouteObject[] = [
  {
    path: 'odeme/adres',
    lazy: async () => ({ Component: (await import('./pages/AddressPage')).AddressPage }),
  },
  {
    path: 'odeme/ozet',
    lazy: async () => ({ Component: (await import('./pages/SummaryPage')).SummaryPage }),
  },
  {
    path: 'odeme/kart/:orderNumber',
    lazy: async () => ({ Component: (await import('./pages/CardPage')).CardPage }),
  },
  {
    path: 'odeme/sonuc',
    lazy: async () => ({ Component: (await import('./pages/ResultPage')).ResultPage }),
  },
];

/** For everybody. */
export const legalRoutes: RouteObject[] = [
  {
    path: 'mesafeli-satis',
    lazy: async () => ({
      Component: (await import('./pages/DistanceSalesPage')).DistanceSalesPage,
    }),
  },
];
