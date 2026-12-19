import i18n from '@/i18n';
import trInfo from './locales/tr-info.json';

/*
 * The texts of the information pages, kept out of the bundle every visitor downloads. Importing this
 * file adds them to `t()`; only src/features/info may use an `info.…` key (eslint.config.js checks
 * that). The titles are in tr.json, because the footer shows them on every page.
 */
i18n.addResourceBundle('tr', 'translation', trInfo);

export { trInfo };
