import 'i18next';
import type trAdmin from './locales/tr-admin.json';
import type tr from './locales/tr.json';

// Makes `t()` reject keys that tr.json and tr-admin.json do not define.
declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'translation';
    resources: { translation: typeof tr & typeof trAdmin };
  }
}
