import i18n from '@/i18n';
import trAdmin from './locales/tr-admin.json';

/*
 * The texts of the admin panel, kept out of the bundle every visitor downloads. Importing this file
 * adds them to `t()`. AdminLayout does it for every page below it, so only code that runs inside the
 * admin panel may use an `admin…` key (eslint.config.js checks that).
 */
i18n.addResourceBundle('tr', 'translation', trAdmin);

export { trAdmin };
