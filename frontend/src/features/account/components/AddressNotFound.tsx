import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { ADDRESSES_PATH } from '../addresses';
import { ErrorNotice } from '@/shared/ui/notice';

/** For a link to an address that is not (or no longer) the user's. */
export function AddressNotFound() {
  const { t } = useTranslation();
  return (
    <>
      <ErrorNotice>{t('account.addresses.notFound')}</ErrorNotice>
      <Link className="link-text self-start" to={ADDRESSES_PATH}>
        {t('account.addresses.backToList')}
      </Link>
    </>
  );
}
