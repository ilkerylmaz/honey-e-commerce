import { createElement } from 'react';
import type { RouteObject } from 'react-router';
import type { InfoPageName } from './InfoPage';

const page = (path: string, name: InfoPageName): RouteObject => ({
  path,
  lazy: async () => {
    const { InfoPage } = await import('./InfoPage');
    return { element: createElement(InfoPage, { name }) };
  },
});

/** The information pages (spec F6 §6.3), linked in the footer. src/app nests them in the store layout. */
export const infoRoutes: RouteObject[] = [
  page('hakkimizda', 'about'),
  page('sss', 'faq'),
  page('iletisim', 'contact'),
  page('iade-kosullari', 'returns'),
  page('kvkk', 'privacyNotice'),
];
