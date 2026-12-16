import { useTranslation } from 'react-i18next';
import type { AddressResponse } from '@/shared/api/generated/model';
import { formatPhone } from '@/shared/lib/phone';
import { variantLabel } from '@/shared/lib/variant-label';
import type { OrderLine } from '@/shared/order/OrderLines';
import { OrderTotals } from '@/shared/order/OrderTotals';

const SECTIONS = {
  preInformation: ['seller', 'buyer', 'products', 'payment', 'delivery', 'withdrawal', 'disputes'],
  distanceSales: [
    'seller',
    'buyer',
    'subject',
    'products',
    'payment',
    'delivery',
    'withdrawal',
    'disputes',
    'effect',
  ],
} as const;

export type LegalDocumentName = keyof typeof SECTIONS;

/** What a document says about the order it is accepted for. */
export type LegalOrder = {
  email: string | undefined;
  shipping: AddressResponse;
  billing: AddressResponse;
  lines: OrderLine[];
  subtotal: string;
  shippingFee: string;
  total: string;
};

type LegalDocumentProps = {
  name: LegalDocumentName;
  /** Without it the buyer and products sections say that they are filled in with the order. */
  order?: LegalOrder;
};

/** The text of a legal document, without its title (spec F4 §9). A draft until a lawyer saw it. */
export function LegalDocument({ name, order }: LegalDocumentProps) {
  const { t } = useTranslation();

  // Both documents have these; TypeScript cannot see that from the two lists together.
  const text = (section: string, part: 'title' | 'text') =>
    t(`legal.${name}.${section}.${part}` as 'legal.preInformation.seller.title');

  return (
    <div className="flex flex-col gap-5 text-control text-ink">
      <p className="rounded-control bg-cream px-4 py-3 text-sm font-semibold">{t('legal.draft')}</p>
      {SECTIONS[name].map((section, index) => (
        <section key={section} className="flex flex-col gap-2">
          <h3 className="font-sans text-body font-semibold">
            {`${index + 1}. ${text(section, 'title')}`}
          </h3>
          {order && section === 'buyer' ? (
            <Buyer order={order} />
          ) : order && section === 'products' ? (
            <Products order={order} />
          ) : (
            <p className="text-muted-foreground">{text(section, 'text')}</p>
          )}
        </section>
      ))}
    </div>
  );
}

function Buyer({ order: { shipping, billing, email } }: { order: LegalOrder }) {
  const { t } = useTranslation();
  const full = (address: AddressResponse) =>
    t('checkout.address.full', {
      line: address.addressLine,
      district: address.districtName,
      city: address.cityName,
    });
  const rows = [
    [t('legal.fields.name'), shipping.fullName],
    ...(email ? [[t('legal.fields.email'), email]] : []),
    [t('legal.fields.phone'), formatPhone(shipping.phone)],
    [t('legal.fields.shippingAddress'), full(shipping)],
    [t('legal.fields.billingAddress'), `${billing.fullName}, ${full(billing)}`],
  ];

  return (
    <dl className="grid gap-x-4 gap-y-1 sm:grid-cols-[auto_minmax(0,1fr)]">
      {rows.map(([label, value]) => (
        <div key={label} className="contents">
          <dt className="text-muted-foreground">{label}</dt>
          <dd className="break-words">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

function Products({ order }: { order: LegalOrder }) {
  const { t } = useTranslation();
  return (
    <>
      <ul className="list-disc pl-5">
        {order.lines.map((line, index) => (
          <li key={index}>
            {t('legal.line', {
              name: line.productName,
              details: variantLabel(line, t),
              count: line.quantity,
            })}
          </li>
        ))}
      </ul>
      <OrderTotals subtotal={order.subtotal} shippingFee={order.shippingFee} total={order.total} />
    </>
  );
}
