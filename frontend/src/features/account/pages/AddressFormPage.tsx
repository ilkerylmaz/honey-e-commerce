import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router';
import { AddressForm } from '@/shared/address/AddressForm';
import { useListAddresses } from '@/shared/api/generated/endpoints/addresses/addresses';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { Button } from '@/shared/ui/button';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { ErrorNotice } from '@/shared/ui/notice';
import { ADDRESSES_PATH, noticeState } from '../addresses';
import { AccountSection } from '../components/AccountSection';
import { AddressNotFound } from '../components/AddressNotFound';

/**
 * /hesabim/adresler/yeni and /hesabim/adresler/:addressId/duzenle. There is no GET for a single
 * address, so editing takes it from the list.
 */
export function AddressFormPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { addressId } = useParams();
  const failureMessage = useFailureMessage();
  const addresses = useListAddresses({ query: { enabled: addressId !== undefined } });
  const title = addressId
    ? t('account.addresses.form.editTitle')
    : t('account.addresses.form.addTitle');

  const form = {
    submitLabel: t('account.addresses.form.submit'),
    onSaved: () => navigate(ADDRESSES_PATH, { state: noticeState({ kind: 'saved' }) }),
    cancel: (
      <Button asChild variant="outline" size="lg">
        <Link to={ADDRESSES_PATH}>{t('account.addresses.form.cancel')}</Link>
      </Button>
    ),
  };

  if (!addressId) {
    return (
      <AccountSection title={title} lead={t('account.addresses.form.lead')} focusOnMount>
        <AddressForm {...form} />
      </AccountSection>
    );
  }

  const address = addresses.data?.find((candidate) => candidate.id === addressId);
  return (
    <AccountSection title={title} lead={t('account.addresses.form.lead')} focusOnMount>
      {addresses.isPending ? (
        <LoadingScreen />
      ) : addresses.isError ? (
        <ErrorNotice>{failureMessage(addresses.error)}</ErrorNotice>
      ) : address ? (
        <AddressForm key={address.id} address={address} {...form} />
      ) : (
        <AddressNotFound />
      )}
    </AccountSection>
  );
}
