import { useQueryClient } from '@tanstack/react-query';
import { Check, Plus } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router';
import {
  getListAddressesQueryKey,
  useListAddresses,
  useUpdateAddress,
} from '@/shared/api/generated/endpoints/addresses/addresses';
import { MAX_ADDRESSES } from '@/shared/address/address-schema';
import type { AddressResponse } from '@/shared/api/generated/model';
import { Button } from '@/shared/ui/button';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import {
  addressDeletePath,
  addressEditPath,
  ADDRESSES_PATH,
  readAddressNotice,
  toAddressRequest,
} from '../addresses';
import { AccountSection } from '../components/AccountSection';
import { ErrorNotice, SuccessNotice } from '@/shared/ui/notice';
import { useFailureMessage } from '@/shared/api/use-failure-message';

type ListNotice = { kind: 'saved' | 'defaultChanged' } | { kind: 'deleted'; title: string };

/** /hesabim/adresler: the saved addresses, the default one first (the backend's order). */
export function AddressesPage() {
  const { t } = useTranslation();
  const location = useLocation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const addresses = useListAddresses();
  const updateAddress = useUpdateAddress();
  const [notice, setNotice] = useState<ListNotice | null>(() => readAddressNotice(location.state));
  const [error, setError] = useState<string | null>(null);

  // The notice came with the navigation; drop it from history so a reload or "back" does not
  // show it again.
  const arrivedWithNotice = readAddressNotice(location.state) !== null;
  useEffect(() => {
    if (arrivedWithNotice) {
      void navigate(ADDRESSES_PATH, { replace: true, state: null });
    }
  }, [arrivedWithNotice, navigate]);

  const makeDefault = async (address: AddressResponse) => {
    setNotice(null);
    setError(null);
    try {
      await updateAddress.mutateAsync({
        id: address.id,
        data: { ...toAddressRequest(address), isDefault: true },
      });
      setNotice({ kind: 'defaultChanged' });
    } catch (failure) {
      setError(failureMessage(failure));
    } finally {
      await queryClient.invalidateQueries({ queryKey: getListAddressesQueryKey() });
    }
  };

  const list = addresses.data ?? [];
  const full = list.length >= MAX_ADDRESSES;
  const pendingId = updateAddress.isPending ? updateAddress.variables.id : null;

  const addButton = full ? (
    <Button size="lg" disabled aria-describedby="address-limit">
      <Plus aria-hidden="true" data-icon="inline-start" />
      {t('account.addresses.add')}
    </Button>
  ) : (
    <Button asChild size="lg">
      <Link to={`${ADDRESSES_PATH}/yeni`}>
        <Plus aria-hidden="true" data-icon="inline-start" />
        {t('account.addresses.add')}
      </Link>
    </Button>
  );

  return (
    <AccountSection
      title={t('account.addresses.title')}
      lead={t('account.addresses.lead')}
      action={addresses.isSuccess ? addButton : undefined}
    >
      {full && (
        <p id="address-limit" className="-mt-2 text-sm text-muted-foreground">
          {t('account.addresses.limitReached')}
        </p>
      )}
      {notice && (
        <SuccessNotice>
          {notice.kind === 'deleted'
            ? t('account.addresses.deleted', { title: notice.title })
            : notice.kind === 'saved'
              ? t('account.addresses.saved')
              : t('account.addresses.defaultChanged')}
        </SuccessNotice>
      )}
      {error && <ErrorNotice>{error}</ErrorNotice>}
      {addresses.isPending ? (
        <LoadingScreen />
      ) : addresses.isError ? (
        <ErrorNotice>{failureMessage(addresses.error)}</ErrorNotice>
      ) : list.length === 0 ? (
        <p className="rounded-[20px] border border-dashed border-line bg-paper p-5 text-body text-muted-foreground">
          {t('account.addresses.empty')}
        </p>
      ) : (
        <ul className="grid gap-4 md:grid-cols-[repeat(auto-fit,minmax(15rem,1fr))]">
          {list.map((address) => (
            <li key={address.id}>
              <AddressCard
                address={address}
                busy={pendingId === address.id}
                onMakeDefault={() => void makeDefault(address)}
              />
            </li>
          ))}
        </ul>
      )}
    </AccountSection>
  );
}

function AddressCard({
  address,
  busy,
  onMakeDefault,
}: {
  address: AddressResponse;
  busy: boolean;
  onMakeDefault: () => void;
}) {
  const { t } = useTranslation();
  const titleId = `address-${address.id}-title`;
  // Visible labels repeat on every card; the hidden part names the address for screen readers.
  const named = (label: string) => (
    <>
      {label}
      <span className="sr-only">: {address.title}</span>
    </>
  );

  return (
    <article
      aria-labelledby={titleId}
      className="flex h-full flex-col gap-3 rounded-[20px] border border-line bg-paper p-4"
    >
      <div className="flex flex-wrap items-center gap-2">
        <h3 id={titleId} className="font-sans text-lg font-semibold break-words text-ink">
          {address.title}
        </h3>
        {address.isDefault && (
          <span className="inline-flex items-center gap-1 rounded-[8px] bg-sage px-2 py-1 text-label font-semibold text-forest">
            <Check aria-hidden="true" className="size-3" />
            {t('account.addresses.default')}
          </span>
        )}
      </div>
      <p className="text-sm break-words text-muted-foreground">
        {address.fullName}
        <br />
        {address.addressLine}
        <br />
        {t('account.addresses.place', {
          district: address.districtName,
          city: address.cityName,
        })}
      </p>
      <div className="mt-auto flex flex-wrap gap-2 pt-1">
        <Button asChild variant="outline">
          <Link to={addressEditPath(address.id)}>{named(t('account.addresses.edit'))}</Link>
        </Button>
        <Button asChild variant="outline">
          <Link to={addressDeletePath(address.id)}>{named(t('account.addresses.delete'))}</Link>
        </Button>
        {!address.isDefault && (
          <Button variant="secondary" disabled={busy} onClick={onMakeDefault}>
            {named(t('account.addresses.makeDefault'))}
          </Button>
        )}
      </div>
    </article>
  );
}
