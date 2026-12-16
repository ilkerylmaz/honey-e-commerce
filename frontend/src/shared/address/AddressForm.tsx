import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { type ReactNode, useState } from 'react';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { ApiError } from '@/shared/api/api-error';
import { applyFieldErrors } from '@/shared/api/field-errors';
import {
  getListAddressesQueryKey,
  useCreateAddress,
  useUpdateAddress,
} from '@/shared/api/generated/endpoints/addresses/addresses';
import { useCities, useDistricts } from '@/shared/api/generated/endpoints/locations/locations';
import type { AddressRequest, AddressResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { useFieldErrorText } from '@/shared/forms/field-error';
import { formatPhone } from '@/shared/lib/phone';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { NativeSelect } from '@/shared/ui/native-select';
import { ErrorNotice } from '@/shared/ui/notice';
import { addressSchema } from './address-schema';

const FIELDS = ['title', 'fullName', 'districtId', 'phone', 'addressLine'] as const;

/** Provinces and districts never change while the app runs (spec F1-auth §6.1). */
const LOCATION_QUERY = { staleTime: Infinity, gcTime: Infinity } as const;

type AddressFormProps = {
  /** The address to change; a new one without it. */
  address?: AddressResponse;
  submitLabel: string;
  /** After the saved address is in the cached list. */
  onSaved: (address: AddressResponse) => unknown;
  /** What leaves the form unsaved: a link or a button. */
  cancel?: ReactNode;
};

/** Adds or changes an address of the customer (spec F1-auth §6.2). */
export function AddressForm({ address, submitLabel, onSaved, cancel }: AddressFormProps) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const fieldErrorText = useFieldErrorText();
  const failureMessage = useFailureMessage();
  const createAddress = useCreateAddress();
  const updateAddress = useUpdateAddress();
  const [formError, setFormError] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(addressSchema),
    defaultValues: {
      title: address?.title ?? '',
      fullName: address?.fullName ?? '',
      cityId: address ? String(address.cityId) : '',
      districtId: address ? String(address.districtId) : '',
      phone: formatPhone(address?.phone),
      addressLine: address?.addressLine ?? '',
    },
  });
  const { errors, isSubmitting } = form.formState;
  const cityId = useWatch({ control: form.control, name: 'cityId' });
  const cities = useCities({ query: LOCATION_QUERY });
  const districts = useDistricts(Number(cityId), {
    query: { ...LOCATION_QUERY, enabled: cityId !== '' },
  });

  const onSubmit = form.handleSubmit(
    async ({ title, fullName, districtId, phone, addressLine }) => {
      setFormError(null);
      const data: AddressRequest = { title, fullName, phone, districtId, addressLine };
      try {
        let saved: AddressResponse;
        if (address) {
          // PUT replaces the address: keep what this form does not show.
          saved = await updateAddress.mutateAsync({
            id: address.id,
            data: {
              ...data,
              ...(address.postalCode ? { postalCode: address.postalCode } : {}),
              isDefault: address.isDefault,
            },
          });
        } else {
          saved = await createAddress.mutateAsync({ data });
        }
        await queryClient.invalidateQueries({ queryKey: getListAddressesQueryKey() });
        await onSaved(saved);
      } catch (error) {
        if (applyFieldErrors(error, FIELDS, form.setError)) {
          return;
        }
        setFormError(
          error instanceof ApiError && error.code === 'RESOURCE_NOT_FOUND'
            ? t('account.addresses.notFound')
            : failureMessage(error),
        );
      }
    },
  );

  const districtPlaceholder =
    cityId === ''
      ? t('account.addresses.form.districtNeedsCity')
      : districts.isPending
        ? t('account.addresses.form.districtsLoading')
        : t('account.addresses.form.districtPlaceholder');

  return (
    <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
      {formError && <ErrorNotice>{formError}</ErrorNotice>}
      {(cities.isError || districts.isError) && (
        <ErrorNotice>{t('account.addresses.form.locationsFailed')}</ErrorNotice>
      )}
      <div className="grid gap-5 sm:grid-cols-2 sm:gap-4">
        <FormField label={t('account.addresses.form.title')} error={fieldErrorText(errors.title)}>
          {(control) => (
            <Input
              {...control}
              {...form.register('title')}
              maxLength={30}
              placeholder={t('account.addresses.form.titlePlaceholder')}
            />
          )}
        </FormField>
        <FormField
          label={t('account.addresses.form.fullName')}
          error={fieldErrorText(errors.fullName)}
        >
          {(control) => (
            <Input
              {...control}
              {...form.register('fullName')}
              maxLength={100}
              autoComplete="name"
              placeholder={t('account.addresses.form.fullNamePlaceholder')}
            />
          )}
        </FormField>
      </div>
      <div className="grid gap-5 sm:grid-cols-3 sm:gap-4">
        <Controller
          control={form.control}
          name="cityId"
          render={({ field, fieldState }) => (
            <FormField
              label={t('account.addresses.form.city')}
              error={fieldErrorText(fieldState.error)}
            >
              {(control) => (
                <NativeSelect
                  {...control}
                  ref={field.ref}
                  name={field.name}
                  value={field.value}
                  onBlur={field.onBlur}
                  onChange={(event) => {
                    field.onChange(event.target.value);
                    // A district belongs to one province: choose again.
                    form.setValue('districtId', '');
                  }}
                  disabled={!cities.isSuccess}
                  autoComplete="address-level1"
                >
                  <option value="" disabled>
                    {t('account.addresses.form.cityPlaceholder')}
                  </option>
                  {cities.data?.map((city) => (
                    <option key={city.id} value={String(city.id)}>
                      {city.name}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
          )}
        />
        <Controller
          control={form.control}
          name="districtId"
          render={({ field, fieldState }) => (
            <FormField
              label={t('account.addresses.form.district')}
              error={fieldErrorText(fieldState.error)}
            >
              {(control) => (
                <NativeSelect
                  {...control}
                  ref={field.ref}
                  name={field.name}
                  value={field.value}
                  onBlur={field.onBlur}
                  onChange={(event) => field.onChange(event.target.value)}
                  disabled={cityId === '' || !districts.isSuccess}
                  autoComplete="address-level2"
                >
                  <option value="" disabled>
                    {districtPlaceholder}
                  </option>
                  {districts.data?.map((district) => (
                    <option key={district.id} value={String(district.id)}>
                      {district.name}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
          )}
        />
        <FormField label={t('account.addresses.form.phone')} error={fieldErrorText(errors.phone)}>
          {(control) => (
            <Input
              {...control}
              {...form.register('phone')}
              type="tel"
              autoComplete="tel-national"
              inputMode="tel"
              placeholder={t('account.addresses.form.phonePlaceholder')}
            />
          )}
        </FormField>
      </div>
      <FormField
        label={t('account.addresses.form.addressLine')}
        hint={t('account.addresses.form.addressLineHint')}
        error={fieldErrorText(errors.addressLine)}
      >
        {(control) => (
          <Input
            {...control}
            {...form.register('addressLine')}
            maxLength={250}
            autoComplete="street-address"
            placeholder={t('account.addresses.form.addressLinePlaceholder')}
          />
        )}
      </FormField>
      <div className="flex flex-wrap gap-3">
        <Button type="submit" size="lg" disabled={isSubmitting}>
          {submitLabel}
        </Button>
        {cancel}
      </div>
    </form>
  );
}
