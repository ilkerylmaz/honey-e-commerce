import { type ReactNode, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import type { ActionNotice } from '@/shared/admin/action';
import { ActionResult } from '@/shared/admin/ActionResult';
import { AdminPage, Panel, PanelTitle } from '@/shared/admin/AdminPage';
import { Facts } from '@/shared/admin/Facts';
import { HistoryLink } from '@/shared/admin/HistoryLink';
import { adminUserPath } from '@/shared/admin/paths';
import { ApiError } from '@/shared/api/api-error';
import { useAdminGetOrder } from '@/shared/api/generated/endpoints/admin-orders/admin-orders';
import { useAdminGetOrderPayments } from '@/shared/api/generated/endpoints/admin-payments/admin-payments';
import type {
  AdminOrderResponse,
  OrderAddressResponse,
  OrderHistoryResponse,
  OrderShipmentResponse,
} from '@/shared/api/generated/model';
import { useCurrentUser } from '@/shared/auth/use-current-user';
import { formatDateTime } from '@/shared/lib/date';
import { formatPrice } from '@/shared/lib/money';
import { formatPhone } from '@/shared/lib/phone';
import { cardLabel } from '@/shared/order/card-label';
import { OrderLines } from '@/shared/order/OrderLines';
import { OrderStatusBadge } from '@/shared/order/OrderStatusBadge';
import { OrderTotals } from '@/shared/order/OrderTotals';
import { ADMIN_ORDERS_PATH, customerOrdersPath, readOrderNumber } from '@/shared/order/paths';
import { Button } from '@/shared/ui/button';
import { LoadError } from '@/shared/ui/load-error';
import { LoadingScreen } from '@/shared/ui/loading-screen';
import { ErrorNotice } from '@/shared/ui/notice';
import { OpenRefund } from '../components/OpenRefund';
import { PaymentsPanel } from '../components/PaymentsPanel';
import { RefundDialog } from '../components/RefundDialog';
import { ShipmentDialog } from '../components/ShipmentDialog';
import { StepDialog } from '../components/StepDialog';
import { availableActions, type OrderAction } from '../lib/actions';

/** `/admin/siparisler/:no` (spec F5 §5.1, §9). */
export function OrderPage() {
  const { t } = useTranslation();
  const { no } = useParams();
  // 'YOK' is no order, so the backend answers as for any unknown one.
  const number = readOrderNumber(no) || 'YOK';
  const order = useAdminGetOrder(number, { query: { refetchOnMount: 'always' } });
  const missing = order.error instanceof ApiError && order.error.status === 404;

  if (order.data && !missing) {
    return <Detail key={number} order={order.data} />;
  }
  return (
    <AdminPage
      title={missing ? t('adminOrders.detail.notFoundTitle') : `#${no}`}
      back={{ to: ADMIN_ORDERS_PATH, label: t('adminOrders.list.title') }}
    >
      {missing ? (
        <ErrorNotice>{t('adminOrders.detail.notFound')}</ErrorNotice>
      ) : order.isError ? (
        <LoadError
          title={t('adminOrders.detail.loadFailed')}
          error={order.error}
          onRetry={() => void order.refetch()}
        />
      ) : (
        <LoadingScreen />
      )}
    </AdminPage>
  );
}

function Detail({ order }: { order: AdminOrderResponse }) {
  const { t } = useTranslation();
  const payments = useAdminGetOrderPayments(order.number, { query: { refetchOnMount: 'always' } });
  const [dialog, setDialog] = useState<OrderAction | null>(null);
  const [notice, setNotice] = useState<ActionNotice | null>(null);

  const { cardAssociation, cardLast4 } = order.payment;
  const card = cardLast4 ? cardLabel(t, cardAssociation, cardLast4) : null;
  const actions = availableActions(order);
  const openRefund = order.refundOpen
    ? payments.data?.refunds.find((refund) => refund.status === 'PENDING')
    : undefined;

  const close = () => setDialog(null);
  const done = (result: ActionNotice) => {
    setDialog(null);
    setNotice(result);
  };

  return (
    <AdminPage
      title={`#${order.number}`}
      lead={`${formatDateTime(order.placedAt)} · ${formatPrice(order.grandTotal)}`}
      back={{ to: ADMIN_ORDERS_PATH, label: t('adminOrders.list.title') }}
      action={
        <div className="flex flex-wrap items-center gap-4">
          <HistoryLink type="ORDER" id={order.id} />
          <OrderStatusBadge status={order.status} />
        </div>
      }
    >
      <ActionResult notice={notice} />
      {openRefund && (
        <OpenRefund
          key={openRefund.lastRequestAt}
          number={order.number}
          refund={openRefund}
          payment={payments.data?.payments.find((payment) => payment.status === 'SUCCEEDED')}
          card={card}
          onDone={done}
        />
      )}
      {order.refundOpen && !payments.data && payments.isError && (
        <ErrorNotice>{t('adminOrders.openRefund.notLoaded')}</ErrorNotice>
      )}
      {actions.length > 0 && (
        <div
          role="group"
          aria-label={t('adminOrders.detail.actions')}
          className="flex flex-wrap gap-3"
        >
          {actions.map((action, index) => (
            <Button
              key={action}
              size="lg"
              variant={index === 0 && action !== 'refund' ? 'default' : 'outline'}
              onClick={() => {
                setNotice(null);
                setDialog(action);
              }}
            >
              {t(`adminOrders.${action}.button`)}
            </Button>
          ))}
        </div>
      )}

      <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1.6fr)_minmax(0,1fr)]">
        <div className="flex min-w-0 flex-col gap-6">
          <Panel aria-labelledby="order-items">
            <PanelTitle id="order-items">{t('adminOrders.detail.items')}</PanelTitle>
            <OrderLines lines={order.items} size="md" />
            <OrderTotals
              subtotal={order.subtotal}
              shippingFee={order.shippingFee}
              total={order.grandTotal}
            />
          </Panel>
          {payments.data ? (
            <PaymentsPanel order={order} payments={payments.data} />
          ) : payments.isError ? (
            <LoadError
              title={t('adminOrders.payments.loadFailed')}
              error={payments.error}
              onRetry={() => void payments.refetch()}
            />
          ) : (
            <LoadingScreen />
          )}
        </div>
        <div className="flex min-w-0 flex-col gap-6">
          <Customer order={order} />
          {order.shipment && <Shipment shipment={order.shipment} deliveredAt={order.deliveredAt} />}
          <Panel aria-labelledby="order-addresses">
            <PanelTitle id="order-addresses">{t('adminOrders.detail.addresses')}</PanelTitle>
            <Address title={t('adminOrders.detail.shipping')} address={order.shippingAddress} />
            <Address title={t('adminOrders.detail.billing')} address={order.billingAddress} />
          </Panel>
          <Panel aria-labelledby="order-history">
            <PanelTitle id="order-history">{t('adminOrders.history.title')}</PanelTitle>
            <ol className="flex flex-col gap-4">
              {order.history.map((entry) => (
                <HistoryEntry key={`${entry.toStatus}-${entry.changedAt}`} entry={entry} />
              ))}
            </ol>
          </Panel>
          <Panel aria-labelledby="order-legal">
            <PanelTitle id="order-legal">{t('adminOrders.legal.title')}</PanelTitle>
            <Facts
              items={order.legalAcceptances.map((legal) => [
                t(`adminOrders.legal.${legal.document}`),
                t('adminOrders.legal.accepted', {
                  version: legal.version,
                  date: formatDateTime(legal.acceptedAt),
                }),
              ])}
            />
          </Panel>
        </div>
      </div>

      {(dialog === 'prepare' || dialog === 'deliver') && (
        <StepDialog number={order.number} step={dialog} onClose={close} onDone={done} />
      )}
      {(dialog === 'ship' || dialog === 'correctShipment') && (
        <ShipmentDialog
          number={order.number}
          shipment={dialog === 'correctShipment' ? order.shipment : undefined}
          onClose={close}
          onDone={done}
        />
      )}
      {(dialog === 'cancel' || dialog === 'refund') && (
        <RefundDialog order={order} step={dialog} card={card} onClose={close} onDone={done} />
      )}
    </AdminPage>
  );
}

function Customer({ order: { customer, customerNote } }: { order: AdminOrderResponse }) {
  const { t } = useTranslation();
  const { profile } = useCurrentUser();
  const name = [customer?.firstName, customer?.lastName].filter(Boolean).join(' ');
  return (
    <Panel aria-labelledby="order-customer">
      <PanelTitle id="order-customer">{t('adminOrders.detail.customer')}</PanelTitle>
      {customer ? (
        <div className="flex flex-col items-start gap-1 text-sm">
          {name && <p className="font-semibold break-words text-ink">{name}</p>}
          <p className="break-all text-ink">{customer.email}</p>
          {profile?.permissions.includes('user:manage') && (
            <Link className="link-text mt-1" to={adminUserPath(customer.id)}>
              {t('adminOrders.detail.customerPage')}
            </Link>
          )}
          <Link className="link-text mt-1" to={customerOrdersPath(customer.id)}>
            {t('adminOrders.detail.customerOrders')}
          </Link>
        </div>
      ) : (
        <p className="text-sm text-muted-foreground">{t('adminOrders.detail.customerDeleted')}</p>
      )}
      {customerNote && (
        <Sub title={t('adminOrders.detail.note')}>
          <p className="text-sm break-words text-ink">{customerNote}</p>
        </Sub>
      )}
    </Panel>
  );
}

function Shipment({
  shipment,
  deliveredAt,
}: {
  shipment: OrderShipmentResponse;
  deliveredAt?: string;
}) {
  const { t } = useTranslation();
  const missing = t('adminOrders.detail.notGiven');
  return (
    <Panel aria-labelledby="order-shipment">
      <PanelTitle id="order-shipment">{t('adminOrders.detail.shipment')}</PanelTitle>
      <Facts
        items={[
          [t('adminOrders.detail.carrier'), shipment.carrier ?? missing],
          [t('adminOrders.detail.trackingNumber'), shipment.trackingNumber ?? missing],
          [t('adminOrders.detail.shippedAt'), formatDateTime(shipment.shippedAt)],
          [t('adminOrders.detail.deliveredAt'), deliveredAt && formatDateTime(deliveredAt)],
        ]}
      />
    </Panel>
  );
}

function Sub({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-1">
      <h3 className="font-sans text-sm font-semibold text-muted-foreground">{title}</h3>
      {children}
    </div>
  );
}

function Address({ title, address }: { title: string; address: OrderAddressResponse }) {
  const { t } = useTranslation();
  return (
    <Sub title={title}>
      <p className="text-sm break-words text-ink">
        {t('checkout.address.person', {
          name: address.fullName,
          phone: formatPhone(address.phone),
        })}
      </p>
      <p className="text-sm break-words text-ink">
        {t('checkout.address.full', {
          line: address.addressLine,
          district: address.districtName,
          city: address.cityName,
        })}
        {address.postalCode && ` ${address.postalCode}`}
      </p>
    </Sub>
  );
}

function HistoryEntry({ entry }: { entry: OrderHistoryResponse }) {
  const { t } = useTranslation();
  return (
    <li className="flex flex-col items-start gap-1">
      <OrderStatusBadge status={entry.toStatus} />
      <p className="text-sm text-muted-foreground">
        {formatDateTime(entry.changedAt)} · {t(`adminOrders.history.actor.${entry.changedBy}`)}
      </p>
      {/* "By an admin" is said already. */}
      {entry.reason && entry.reason !== 'ADMIN' && (
        <p className="text-sm text-ink">{t(`adminOrders.history.reason.${entry.reason}`)}</p>
      )}
    </li>
  );
}
