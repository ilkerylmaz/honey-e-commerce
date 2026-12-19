import 'i18next';
import type trAdmin from './locales/tr-admin.json';
import type trInfo from './locales/tr-info.json';
import type tr from './locales/tr.json';

// Makes `t()` reject keys that none of the files defines.
declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'translation';
    resources: { translation: typeof tr & typeof trAdmin & typeof trInfo };
  }
}
