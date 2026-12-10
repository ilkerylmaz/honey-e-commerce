import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router';
import { ApiError } from '@/shared/api/api-error';
import {
  getListAddressesQueryKey,
  useDeleteAddress,
  useListAddresses,
} from '@/shared/api/generated/endpoints/addresses/addresses';
import type { AddressResponse } from '@/shared/api/generated/model';
import { Button } from '@/shared/ui/button';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { ADDRESSES_PATH, noticeState } from '../addresses';
import { AccountSection } from '../components/AccountSection';
import { AddressNotFound } from '../components/AddressNotFound';
import { ErrorNotice } from '../components/Notice';
import { useFailureMessage } from '@/shared/api/use-failure-message';

/** /hesabim/adresler/:addressId/sil: the confirmation step (Figma "Adres silme onayı"). */
export function AddressDeletePage() {
  const { t } = useTranslation();
  const { addressId } = useParams();
  const failureMessage = useFailureMessage();
  const addresses = useListAddresses();
  const address = addresses.data?.find((candidate) => candidate.id === addressId);

  if (address) {
    return <AddressDeleteConfirm address={address} />;
  }
  return (
    <AccountSection title={t('account.addresses.title')} lead={t('account.addresses.lead')}>
      {addresses.isPending ? (
        <LoadingScreen />
      ) : addresses.isError ? (
        <ErrorNotice>{failureMessage(addresses.error)}</ErrorNotice>
      ) : (
        <AddressNotFound />
      )}
    </AccountSection>
  );
}

function AddressDeleteConfirm({ address }: { address: AddressResponse }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const deleteAddress = useDeleteAddress();
  const [error, setError] = useState<string | null>(null);

  const onDelete = async () => {
    setError(null);
    try {
      await deleteAddress.mutateAsync({ id: address.id });
    } catch (failure) {
      setError(
        failure instanceof ApiError && failure.code === 'RESOURCE_NOT_FOUND'
          ? t('account.addresses.notFound')
          : failureMessage(failure),
      );
      return;
    }
    // Leave first: refreshing the list here would turn this page into "not found".
    await navigate(ADDRESSES_PATH, {
      state: noticeState({ kind: 'deleted', title: address.title }),
    });
    queryClient.setQueryData(getListAddressesQueryKey(), (list: AddressResponse[] | undefined) =>
      list?.filter((candidate) => candidate.id !== address.id),
    );
    // Deleting the default address makes another one the default: fetch the real state.
    void queryClient.invalidateQueries({ queryKey: getListAddressesQueryKey() });
  };

  return (
    <AccountSection
      title={t('account.addresses.deletion.title', { title: address.title })}
      lead={t('account.addresses.deletion.text')}
      focusOnMount
    >
      {error && <ErrorNotice>{error}</ErrorNotice>}
      <div className="flex flex-col gap-2 rounded-[20px] border border-line bg-paper p-4">
        <p className="text-lg font-semibold break-words text-ink">{address.title}</p>
        <p className="text-sm break-words text-muted-foreground">
          {address.addressLine} ·{' '}
          {t('account.addresses.place', { district: address.districtName, city: address.cityName })}
        </p>
      </div>
      <div className="flex flex-wrap gap-3">
        <Button asChild variant="outline" size="lg">
          <Link to={ADDRESSES_PATH}>{t('account.addresses.deletion.cancel')}</Link>
        </Button>
        <Button
          type="button"
          variant="danger"
          size="lg"
          disabled={deleteAddress.isPending}
          onClick={() => void onDelete()}
        >
          {t('account.addresses.deletion.confirm')}
        </Button>
      </div>
    </AccountSection>
  );
}
