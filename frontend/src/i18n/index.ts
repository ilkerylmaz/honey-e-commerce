import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import tr from './locales/tr.json';

void i18n.use(initReactI18next).init({
  lng: 'tr',
  fallbackLng: 'tr',
  resources: { tr: { translation: tr } },
  // The resources are bundled, so initialise before the first render.
  initAsync: false,
  // React already escapes rendered strings.
  interpolation: { escapeValue: false },
});

export default i18n;
