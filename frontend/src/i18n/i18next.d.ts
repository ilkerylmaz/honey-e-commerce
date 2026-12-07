import 'i18next';
import type tr from './locales/tr.json';

// Makes `t()` reject keys that tr.json does not define.
declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'translation';
    resources: { translation: typeof tr };
  }
}
