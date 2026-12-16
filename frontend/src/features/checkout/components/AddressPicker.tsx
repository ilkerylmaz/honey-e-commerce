import { useTranslation } from 'react-i18next';
import type { AddressResponse } from '@/shared/api/generated/model';
import { formatPhone } from '@/shared/lib/phone';
import { cn } from '@/shared/lib/utils';

type AddressPickerProps = {
  /** What is being chosen, for screen readers and as the radio group's name. */
  label: string;
  name: string;
  addresses: AddressResponse[];
  selectedId: string | undefined;
  onSelect: (id: string) => void;
  onEdit: (address: AddressResponse) => void;
};

/** The saved addresses as radio cards (Figma "Adres seçenekleri"). */
export function AddressPicker({
  label,
  name,
  addresses,
  selectedId,
  onSelect,
  onEdit,
}: AddressPickerProps) {
  const { t } = useTranslation();

  return (
    <fieldset className="flex min-w-0 flex-col gap-3">
      <legend className="sr-only">{label}</legend>
      {addresses.map((address) => {
        const selected = address.id === selectedId;
        const detailsId = `${name}-${address.id}-details`;
        return (
          <div
            key={address.id}
            className={cn(
              'relative grid items-start gap-x-3.5 gap-y-1 rounded-[16px] border p-4 sm:grid-cols-[minmax(0,1fr)_auto]',
              selected
                ? 'border-focus bg-paper ring-1 ring-focus'
                : 'border-line bg-surface hover:border-control',
            )}
          >
            <label className="flex min-w-0 cursor-pointer items-start gap-3.5 after:absolute after:inset-0">
              <input
                type="radio"
                name={name}
                value={address.id}
                checked={selected}
                onChange={() => onSelect(address.id)}
                aria-describedby={detailsId}
                className="mt-0.5 size-5.5 shrink-0 accent-focus"
              />
              <span className="flex flex-wrap items-center gap-2 text-body font-semibold break-words text-ink">
                {address.title}
                {address.isDefault && (
                  <span className="rounded-[8px] bg-sage px-2 py-0.5 text-label text-forest">
                    {t('account.addresses.default')}
                  </span>
                )}
              </span>
            </label>
            {/* Above the label's click area, which covers the whole card. */}
            <button
              type="button"
              className="link-text relative z-10 order-last ml-9 min-h-8 justify-self-start text-sm sm:order-none sm:ml-0"
              onClick={() => onEdit(address)}
            >
              {t('account.addresses.edit')}
              <span className="sr-only">: {address.title}</span>
            </button>
            <p
              id={detailsId}
              className="ml-9 text-sm break-words text-muted-foreground sm:col-span-full"
            >
              {t('checkout.address.person', {
                name: address.fullName,
                phone: formatPhone(address.phone),
              })}
              <span className="block text-control text-ink">
                {t('checkout.address.full', {
                  line: address.addressLine,
                  district: address.districtName,
                  city: address.cityName,
                })}
              </span>
            </p>
          </div>
        );
      })}
    </fieldset>
  );
}
